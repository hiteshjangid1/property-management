package com.propertymanagement.payments.gateway;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Configuration for the online payment gateway. The dummy adapter is the safe default. */
@ConfigurationProperties(prefix = "app.gateway")
public class GatewayProperties {

	/** {@code dummy} or {@code razorpay}. */
	private String provider = "dummy";

	private String keyId;

	private String keySecret;

	private String webhookSecret;

	private String baseUrl = "https://api.razorpay.com";

	public String getProvider() {
		return provider;
	}

	public void setProvider(String provider) {
		this.provider = provider;
	}

	public String getKeyId() {
		return keyId;
	}

	public void setKeyId(String keyId) {
		this.keyId = keyId;
	}

	public String getKeySecret() {
		return keySecret;
	}

	public void setKeySecret(String keySecret) {
		this.keySecret = keySecret;
	}

	public String getWebhookSecret() {
		return webhookSecret;
	}

	public void setWebhookSecret(String webhookSecret) {
		this.webhookSecret = webhookSecret;
	}

	public String getBaseUrl() {
		return baseUrl;
	}

	public void setBaseUrl(String baseUrl) {
		this.baseUrl = baseUrl;
	}
}
