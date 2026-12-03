package com.propertymanagement.notification.service;

import com.propertymanagement.common.error.ApiException;
import com.propertymanagement.iam.domain.AppUser;
import com.propertymanagement.iam.repository.AppUserRepository;
import com.propertymanagement.lease.domain.LeaseParty;
import com.propertymanagement.lease.domain.PartyRole;
import com.propertymanagement.lease.domain.Person;
import com.propertymanagement.lease.repository.LeasePartyRepository;
import com.propertymanagement.lease.repository.PersonRepository;
import com.propertymanagement.notification.NotificationProperties;
import com.propertymanagement.notification.domain.Notification;
import com.propertymanagement.notification.domain.NotificationChannel;
import com.propertymanagement.notification.domain.NotificationEvent;
import com.propertymanagement.notification.domain.NotificationSetting;
import com.propertymanagement.notification.domain.NotificationStatus;
import com.propertymanagement.notification.repository.NotificationRepository;
import com.propertymanagement.notification.repository.NotificationSettingRepository;
import com.propertymanagement.notification.sender.NotificationSender;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Renders templates and writes one outbox row per recipient and channel. Delivery failures are
 * recorded on the row and never roll back the business transaction that triggered them.
 */
@Service
public class NotificationService {

	private static final Logger log = LoggerFactory.getLogger(NotificationService.class);
	private static final Pattern PLACEHOLDER = Pattern.compile("\\{([a-zA-Z]+)}");

	private final NotificationRepository notificationRepository;
	private final NotificationSettingRepository settingRepository;
	private final List<NotificationSender> senders;
	private final NotificationProperties properties;
	private final LeasePartyRepository partyRepository;
	private final PersonRepository personRepository;
	private final AppUserRepository userRepository;

	public NotificationService(NotificationRepository notificationRepository,
			NotificationSettingRepository settingRepository, List<NotificationSender> senders,
			NotificationProperties properties, LeasePartyRepository partyRepository,
			PersonRepository personRepository, AppUserRepository userRepository) {
		this.notificationRepository = notificationRepository;
		this.settingRepository = settingRepository;
		this.senders = senders;
		this.properties = properties;
		this.partyRepository = partyRepository;
		this.personRepository = personRepository;
		this.userRepository = userRepository;
	}

	public record Recipient(UUID userId, String name, String email, String phone) {
	}

	// ---- Recipients ----------------------------------------------------

	@Transactional(readOnly = true)
	public List<Recipient> leaseTenants(UUID leaseId) {
		List<Recipient> recipients = new ArrayList<>();
		for (LeaseParty party : partyRepository.findAllByLeaseIdAndPartyRoleIn(leaseId,
				List.of(PartyRole.PRIMARY_TENANT, PartyRole.CO_TENANT))) {
			personRepository.findById(party.getPersonId()).ifPresent(person -> recipients.add(fromPerson(person)));
		}
		return recipients;
	}

	@Transactional(readOnly = true)
	public List<Recipient> user(UUID userId) {
		if (userId == null) {
			return List.of();
		}
		return userRepository.findById(userId)
				.map(user -> List.of(fromUser(user)))
				.orElse(List.of());
	}

	public Recipient fromUser(AppUser user) {
		return new Recipient(user.getId(), user.getFullName(), user.getEmail(), user.getPhone());
	}

	private Recipient fromPerson(Person person) {
		return new Recipient(person.getUserId(), person.getFullName(), person.getEmail(), person.getPhone());
	}

	// ---- Sending -------------------------------------------------------

	@Transactional
	public List<Notification> notify(NotificationEvent event, List<Recipient> recipients, Map<String, ?> vars,
			String relatedType, UUID relatedId, String dedupeBase) {
		NotificationSetting setting = setting(event);
		List<Notification> sent = new ArrayList<>();
		if (!setting.isEnabled()) {
			return sent;
		}
		Set<NotificationChannel> channels = setting.channelSet();
		for (Recipient recipient : recipients) {
			Map<String, Object> values = new java.util.HashMap<>(vars);
			values.putIfAbsent("name", recipient.name() == null ? "Resident" : recipient.name());
			String subject = render(event.subjectTemplate(), values);
			String body = render(event.bodyTemplate(), values);
			for (NotificationChannel channel : channels) {
				String address = address(channel, recipient);
				if (address == null) {
					continue;
				}
				String dedupe = dedupeBase == null ? null
						: dedupeBase + ":" + channel + ":" + (recipient.userId() != null ? recipient.userId() : address);
				if (dedupe != null && notificationRepository.existsByDedupeKey(dedupe)) {
					continue;
				}
				sent.add(deliver(event, channel, recipient, address, subject, body, relatedType, relatedId, dedupe));
			}
		}
		return sent;
	}

	private Notification deliver(NotificationEvent event, NotificationChannel channel, Recipient recipient,
			String address, String subject, String body, String relatedType, UUID relatedId, String dedupe) {
		Notification notification = new Notification();
		notification.setEvent(event);
		notification.setChannel(channel);
		notification.setRecipientUserId(recipient.userId());
		notification.setRecipientAddress(channel == NotificationChannel.IN_APP ? null : address);
		notification.setSubject(truncate(subject, 255));
		notification.setBody(truncate(body, 2000));
		notification.setRelatedType(relatedType);
		notification.setRelatedId(relatedId);
		notification.setDedupeKey(dedupe);

		if (channel == NotificationChannel.IN_APP) {
			notification.setStatus(NotificationStatus.DELIVERED);
			notification.setSentAt(Instant.now());
		} else {
			String templateId = properties.getDltTemplates().get(event.name());
			notification.setTemplateId(templateId);
			if ((channel == NotificationChannel.SMS || channel == NotificationChannel.WHATSAPP)
					&& (templateId == null || templateId.isBlank())) {
				notification.setStatus(NotificationStatus.SKIPPED);
				notification.setError("No DLT-registered template for " + event.name());
			} else {
				NotificationSender sender = senders.stream().filter(s -> s.supports(channel)).findFirst().orElse(null);
				if (sender == null) {
					notification.setStatus(NotificationStatus.SKIPPED);
					notification.setError("No adapter configured for " + channel);
				} else {
					try {
						NotificationSender.DeliveryResult result =
								sender.send(channel, address, subject, body, templateId);
						notification.setStatus(result.delivered() ? NotificationStatus.SENT : NotificationStatus.FAILED);
						notification.setError(result.error());
						notification.setSentAt(result.delivered() ? Instant.now() : null);
					} catch (RuntimeException ex) {
						log.warn("Notification delivery failed on {}: {}", channel, ex.getMessage());
						notification.setStatus(NotificationStatus.FAILED);
						notification.setError(truncate(ex.getMessage(), 500));
					}
				}
			}
		}
		return notificationRepository.save(notification);
	}

	// ---- Inbox and settings -------------------------------------------

	@Transactional(readOnly = true)
	public Page<Notification> inbox(UUID userId, Pageable pageable) {
		return notificationRepository.findAllByRecipientUserIdAndChannel(userId, NotificationChannel.IN_APP, pageable);
	}

	@Transactional(readOnly = true)
	public long unread(UUID userId) {
		return notificationRepository.countByRecipientUserIdAndChannelAndReadAtIsNull(userId, NotificationChannel.IN_APP);
	}

	@Transactional
	public Notification markRead(UUID userId, UUID notificationId) {
		Notification notification = notificationRepository.findByIdAndRecipientUserId(notificationId, userId)
				.orElseThrow(() -> ApiException.notFound("NOTIFICATION_NOT_FOUND", "Notification not found"));
		if (notification.getReadAt() == null) {
			notification.setReadAt(Instant.now());
			notificationRepository.save(notification);
		}
		return notification;
	}

	@Transactional(readOnly = true)
	public Page<Notification> log(NotificationEvent event, Pageable pageable) {
		return event == null ? notificationRepository.findAll(pageable)
				: notificationRepository.findAllByEvent(event, pageable);
	}

	@Transactional(readOnly = true)
	public List<NotificationSetting> settings() {
		return Arrays.stream(NotificationEvent.values()).map(this::setting).toList();
	}

	@Transactional(readOnly = true)
	public NotificationSetting setting(NotificationEvent event) {
		return settingRepository.findById(event).orElseGet(() -> NotificationSetting.defaults(event));
	}

	@Transactional
	public NotificationSetting updateSetting(NotificationEvent event, boolean enabled, Set<NotificationChannel> channels) {
		NotificationSetting setting = settingRepository.findById(event).orElseGet(() -> NotificationSetting.defaults(event));
		setting.setEnabled(enabled);
		if (channels != null) {
			setting.setChannelSet(channels);
		}
		return settingRepository.save(setting);
	}

	// ---- Helpers -------------------------------------------------------

	static String render(String template, Map<String, ?> values) {
		Matcher matcher = PLACEHOLDER.matcher(template);
		StringBuilder out = new StringBuilder();
		while (matcher.find()) {
			Object value = values.get(matcher.group(1));
			matcher.appendReplacement(out, Matcher.quoteReplacement(value == null ? "" : value.toString()));
		}
		matcher.appendTail(out);
		return out.toString().trim();
	}

	private String address(NotificationChannel channel, Recipient recipient) {
		return switch (channel) {
			case IN_APP -> recipient.userId() == null ? null : recipient.userId().toString();
			case EMAIL -> blankToNull(recipient.email());
			case SMS, WHATSAPP -> blankToNull(recipient.phone());
		};
	}

	private static String blankToNull(String value) {
		return value == null || value.isBlank() ? null : value;
	}

	private static String truncate(String value, int max) {
		return value == null || value.length() <= max ? value : value.substring(0, max);
	}
}
