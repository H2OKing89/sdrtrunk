/*
 * *****************************************************************************
 * Copyright (C) 2014-2026 Dennis Sheirer
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>
 * ****************************************************************************
 */

package io.github.dsheirer.web.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * REST representation of a {@link io.github.dsheirer.audio.broadcast.BroadcastConfiguration}.
 *
 * <p>The {@code type} discriminator field drives which extra fields are populated:
 * <ul>
 *   <li>BROADCASTIFY_CALL, RDIOSCANNER_CALL: {@code apiKey}, {@code systemId}</li>
 *   <li>BROADCASTIFY (feed): {@code mountPoint}, {@code password}, {@code genre},
 *       {@code description}, {@code feedId}</li>
 *   <li>ICECAST_HTTP, ICECAST_TCP: {@code mountPoint}, {@code password}, {@code genre},
 *       {@code description}, {@code bitRate}</li>
 *   <li>OPENMHZ: {@code apiKey}, {@code systemName}</li>
 *   <li>SHOUTCAST_V1: {@code password}, {@code genre}, {@code description}</li>
 *   <li>SHOUTCAST_V2: {@code password}, {@code streamId}, {@code userId}, {@code genre}</li>
 * </ul>
 */
public class BroadcastConfigDTO
{
    // ── Common fields ─────────────────────────────────────────────────────────
    private String id;
    @NotBlank(message = "name is required")
    private String name;
    @NotBlank(message = "type is required")
    private String type;
    private String host;
    @Min(1) @Max(65535)
    private Integer port;
    private boolean enabled;

    // ── Stream / call push types ──────────────────────────────────────────────
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String apiKey;
    private Integer systemId;

    // ── Icecast / Broadcastify feed / Shoutcast ───────────────────────────────
    private String mountPoint;
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String password;
    private String genre;
    private String description;
    private Integer bitRate;

    // ── Broadcastify feed ─────────────────────────────────────────────────────
    private Integer feedId;

    // ── OpenMHz ───────────────────────────────────────────────────────────────
    private String systemName;

    // ── Shoutcast V2 ─────────────────────────────────────────────────────────
    private Integer streamId;
    private String userId;

    // ── Alias-list assignment (reverse-lookup) ────────────────────────────────
    // Jackson reads/writes this field directly (preserving null vs empty distinction).
    // The public getter coerces null→emptyList for safe Java consumers; @JsonIgnore
    // prevents it from shadowing the field-level serialisation.
    @JsonProperty("aliasListNames")
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private List<String> aliasListNames;

    public BroadcastConfigDTO() {}

    // ── Common getters / setters ─────────────────────────────────────────────

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getType() { return type; }
    public void setType(String type) { this.type = type; }

    public String getHost() { return host; }
    public void setHost(String host) { this.host = host; }

    public Integer getPort() { return port; }
    public void setPort(Integer port) { this.port = port; }

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }

    // ── Type-specific getters / setters ──────────────────────────────────────

    public String getApiKey() { return apiKey; }
    public void setApiKey(String apiKey) { this.apiKey = apiKey; }

    public Integer getSystemId() { return systemId; }
    public void setSystemId(Integer systemId) { this.systemId = systemId; }

    public String getMountPoint() { return mountPoint; }
    public void setMountPoint(String mountPoint) { this.mountPoint = mountPoint; }

    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }

    public String getGenre() { return genre; }
    public void setGenre(String genre) { this.genre = genre; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public Integer getBitRate() { return bitRate; }
    public void setBitRate(Integer bitRate) { this.bitRate = bitRate; }

    public Integer getFeedId() { return feedId; }
    public void setFeedId(Integer feedId) { this.feedId = feedId; }

    public String getSystemName() { return systemName; }
    public void setSystemName(String systemName) { this.systemName = systemName; }

    public Integer getStreamId() { return streamId; }
    public void setStreamId(Integer streamId) { this.streamId = streamId; }

    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }

    /**
     * Returns the alias-list names assigned to this broadcast configuration.
     *
     * <p>This getter is for safe Java consumers only — it always returns a non-null,
     * unmodifiable view ({@link Collections#emptyList()} when the backing field is
     * {@code null}).  Jackson does <em>not</em> use this method; it reads/writes the
     * {@code aliasListNames} field directly via {@code @JsonProperty} so that {@code null}
     * (field absent in JSON) and {@code []} (explicit empty array) remain distinguishable
     * across round-trips.
     */
    @JsonIgnore
    public List<String> getAliasListNames() { return aliasListNames != null ? Collections.unmodifiableList(aliasListNames) : Collections.emptyList(); }
    /** @see #getAliasListNames() for the null/empty-list asymmetry between this setter and the getter. */
    public void setAliasListNames(List<String> aliasListNames) { this.aliasListNames = aliasListNames != null ? new ArrayList<>(aliasListNames) : null; }
}
