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

import io.github.dsheirer.web.dto.validation.ValidAliasIdentifier;
import jakarta.validation.constraints.NotBlank;
import java.util.Objects;

/**
 * Discriminated-union representation of a single {@link io.github.dsheirer.alias.id.AliasID}.
 *
 * <p>The {@code type} field is always present and corresponds to
 * {@link io.github.dsheirer.alias.id.AliasIDType#name()}.
 * Only the fields relevant to the concrete identifier type are populated;
 * all others are {@code null} / 0.
 *
 * <table>
 *   <tr><th>type</th><th>populated fields</th></tr>
 *   <tr><td>TALKGROUP</td><td>protocol, value</td></tr>
 *   <tr><td>TALKGROUP_RANGE</td><td>protocol, minValue, maxValue</td></tr>
 *   <tr><td>RADIO_ID</td><td>protocol, value</td></tr>
 *   <tr><td>RADIO_ID_RANGE</td><td>protocol, minValue, maxValue</td></tr>
 *   <tr><td>P25_FULLY_QUALIFIED_TALKGROUP</td><td>protocol, wacn, system, value</td></tr>
 *   <tr><td>P25_FULLY_QUALIFIED_RADIO_ID</td><td>protocol, wacn, system, value</td></tr>
 *   <tr><td>UNIT_STATUS</td><td>status</td></tr>
 *   <tr><td>STATUS</td><td>status</td></tr>
 *   <tr><td>BROADCAST_CHANNEL</td><td>channelName</td></tr>
 *   <tr><td>PRIORITY</td><td>priority</td></tr>
 *   <tr><td>ESN</td><td>esn</td></tr>
 *   <tr><td>DCS</td><td>dcsCode (toString)</td></tr>
 *   <tr><td>LOJACK</td><td>loJackId, loJackFunction</td></tr>
 *   <tr><td>RECORD, TONES, others</td><td>displayValue (toString fallback)</td></tr>
 * </table>
 */
@ValidAliasIdentifier
public class AliasIdentifierDTO
{
    @NotBlank(message = "type is required")
    private String type;
    private String protocol;
    private Integer value;
    private Integer minValue;
    private Integer maxValue;
    private Integer wacn;
    private Integer system;
    private Integer status;
    private String channelName;
    private Integer priority;
    private String esn;
    private String dcsCode;
    private String loJackId;
    private String loJackFunction;
    private String displayValue;

    public AliasIdentifierDTO()
    {
    }

    // ── type ──────────────────────────────────────────────────────────────────

    public String getType() { return type; }
    public void setType(String type) { this.type = type; }

    // ── protocol-based identifiers ────────────────────────────────────────────

    public String getProtocol() { return protocol; }
    public void setProtocol(String protocol) { this.protocol = protocol; }

    public Integer getValue() { return value; }
    public void setValue(Integer value) { this.value = value; }

    public Integer getMinValue() { return minValue; }
    public void setMinValue(Integer minValue) { this.minValue = minValue; }

    public Integer getMaxValue() { return maxValue; }
    public void setMaxValue(Integer maxValue) { this.maxValue = maxValue; }

    // ── P25 fully-qualified ───────────────────────────────────────────────────

    public Integer getWacn() { return wacn; }
    public void setWacn(Integer wacn) { this.wacn = wacn; }

    public Integer getSystem() { return system; }
    public void setSystem(Integer system) { this.system = system; }

    // ── status ────────────────────────────────────────────────────────────────

    public Integer getStatus() { return status; }
    public void setStatus(Integer status) { this.status = status; }

    // ── broadcast channel ─────────────────────────────────────────────────────

    public String getChannelName() { return channelName; }
    public void setChannelName(String channelName) { this.channelName = channelName; }

    // ── audio priority ────────────────────────────────────────────────────────

    public Integer getPriority() { return priority; }
    public void setPriority(Integer priority) { this.priority = priority; }

    // ── ESN ───────────────────────────────────────────────────────────────────

    public String getEsn() { return esn; }
    public void setEsn(String esn) { this.esn = esn; }

    // ── DCS ───────────────────────────────────────────────────────────────────

    public String getDcsCode() { return dcsCode; }
    public void setDcsCode(String dcsCode) { this.dcsCode = dcsCode; }

    // ── LoJack ────────────────────────────────────────────────────────────────

    public String getLoJackId() { return loJackId; }
    public void setLoJackId(String loJackId) { this.loJackId = loJackId; }

    public String getLoJackFunction() { return loJackFunction; }
    public void setLoJackFunction(String loJackFunction) { this.loJackFunction = loJackFunction; }

    // ── fallback ──────────────────────────────────────────────────────────────

    public String getDisplayValue() { return displayValue; }
    public void setDisplayValue(String displayValue) { this.displayValue = displayValue; }

    @Override
    public boolean equals(Object o)
    {
        if(this == o) return true;
        if(!(o instanceof AliasIdentifierDTO that)) return false;
        return Objects.equals(type, that.type)
                && Objects.equals(protocol, that.protocol)
                && Objects.equals(value, that.value)
                && Objects.equals(minValue, that.minValue)
                && Objects.equals(maxValue, that.maxValue)
                && Objects.equals(wacn, that.wacn)
                && Objects.equals(system, that.system)
                && Objects.equals(status, that.status)
                && Objects.equals(channelName, that.channelName)
                && Objects.equals(priority, that.priority)
                && Objects.equals(esn, that.esn)
                && Objects.equals(dcsCode, that.dcsCode)
                && Objects.equals(loJackId, that.loJackId)
                && Objects.equals(loJackFunction, that.loJackFunction)
                && Objects.equals(displayValue, that.displayValue);
    }

    @Override
    public int hashCode()
    {
        return Objects.hash(type, protocol, value, minValue, maxValue, wacn, system, status,
                channelName, priority, esn, dcsCode, loJackId, loJackFunction, displayValue);
    }
}
