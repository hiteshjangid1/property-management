package com.propertymanagement.notification.sender.whatsapp;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** WhatsApp Business (Cloud API) settings. Disabled by default; the logging sender is used. */
@ConfigurationProperties(prefix = "app.whatsapp")
public class WhatsAppProperties {

	private boolean enabled = false;

	private String phoneNumberId;

	private String accessToken;

	private String apiVersion = "v20.0";

	private String languageCode = "en";

	public boolean isEnabled() {
		return enabled;
	}

	public void setEnabled(boolean enabled) {
		this.enabled = enabled;
	}

	public String getPhoneNumberId() {
		return phoneNumberId;
	}

	public void setPhoneNumberId(String phoneNumberId) {
		this.phoneNumberId = phoneNumberId;
	}

	public String getAccessToken() {
		return accessToken;
	}

	public void setAccessToken(String accessToken) {
		this.accessToken = accessToken;
	}

	public String getApiVersion() {
		return apiVersion;
	}

	public void setApiVersion(String apiVersion) {
		this.apiVersion = apiVersion;
	}

	public String getLanguageCode() {
		return languageCode;
	}

	public void setLanguageCode(String languageCode) {
		this.languageCode = languageCode;
	}
}
