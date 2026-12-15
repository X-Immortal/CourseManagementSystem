package edu.course.schoolsync;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "app.school-sync")
public class SchoolSyncProperties {
    private String mode = "live";
    private int connectTimeoutMs = 15000;
    private int readTimeoutMs = 30000;
    private int catalogConcurrency = 4;
    private int authTtlSeconds = 300;
    private String casBase = "https://authserver.nju.edu.cn";
    private String portalBase = "https://ehall.nju.edu.cn";
    private String appBase = "https://ehallapp.nju.edu.cn";

    public String getMode() {
        return mode;
    }

    public void setMode(String mode) {
        this.mode = mode == null ? "live" : mode.trim().toLowerCase();
    }

    public boolean isFixtureMode() {
        return "fixture".equalsIgnoreCase(mode);
    }

    public int getConnectTimeoutMs() {
        return connectTimeoutMs;
    }

    public void setConnectTimeoutMs(int connectTimeoutMs) {
        this.connectTimeoutMs = connectTimeoutMs;
    }

    public int getReadTimeoutMs() {
        return readTimeoutMs;
    }

    public void setReadTimeoutMs(int readTimeoutMs) {
        this.readTimeoutMs = readTimeoutMs;
    }

    public int getCatalogConcurrency() {
        return Math.max(1, Math.min(8, catalogConcurrency));
    }

    public void setCatalogConcurrency(int catalogConcurrency) {
        this.catalogConcurrency = catalogConcurrency;
    }

    public int getAuthTtlSeconds() {
        return Math.max(60, authTtlSeconds);
    }

    public void setAuthTtlSeconds(int authTtlSeconds) {
        this.authTtlSeconds = authTtlSeconds;
    }

    public String getCasBase() {
        return casBase;
    }

    public void setCasBase(String casBase) {
        this.casBase = casBase;
    }

    public String getPortalBase() {
        return portalBase;
    }

    public void setPortalBase(String portalBase) {
        this.portalBase = portalBase;
    }

    public String getAppBase() {
        return appBase;
    }

    public void setAppBase(String appBase) {
        this.appBase = appBase;
    }
}
