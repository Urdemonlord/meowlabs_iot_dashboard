package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.squareup.moshi.JsonClass

// ==========================================
// 1. JSON PAYLOAD SCHEMA (Device Descriptors)
// ==========================================

@JsonClass(generateAdapter = true)
data class JsonValueRange(
    val min: Double? = null,
    val max: Double? = null
)

@JsonClass(generateAdapter = true)
data class JsonThreshold(
    val level: String, // "warning", "critical"
    val above: Double? = null,
    val below: Double? = null
)

@JsonClass(generateAdapter = true)
data class JsonField(
    val field_id: String,
    val label: String,
    val widget_type: String, // "gauge", "sparkline", "bar", "toggle", "map_pin", "log_feed", "heatmap", "numeric"
    val value: Double? = null, // simplified scalar value
    val string_value: String? = null, // for log feed / status
    val map_lat: Double? = null, // map pinpoint latitude
    val map_lng: Double? = null, // map pinpoint longitude
    val unit: String? = null,
    val value_range: JsonValueRange? = null,
    val thresholds: List<JsonThreshold>? = null
)

@JsonClass(generateAdapter = true)
data class JsonDevice(
    val device_id: String,
    val device_name: String,
    val device_type: String,
    val location: String? = null,
    val last_seen: String? = null,
    val status: String? = "online",
    val fields: List<JsonField> = emptyList()
)

// ==========================================
// 2. ROOM PERSISTENCE ENTITIES
// ==========================================

@Entity(tableName = "devices")
data class DeviceEntity(
    @PrimaryKey val deviceId: String,
    val deviceName: String,
    val deviceType: String,
    val location: String,
    val lastSeen: Long,
    val status: String, // "online" | "offline"
    val groupId: String, // Room or Zone
    val fieldsJson: String, // Serialized list of JsonField
    val isPinned: Boolean = false,
    val isHidden: Boolean = false
)

@Entity(tableName = "telemetry")
data class TelemetryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val deviceId: String,
    val fieldId: String,
    val value: Double,
    val timestamp: Long
)

@Entity(tableName = "pending_commands")
data class PendingCommandEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val deviceId: String,
    val fieldId: String,
    val commandValue: Double, // e.g. 1.0 (ON) or 0.0 (OFF)
    val timestamp: Long = System.currentTimeMillis(),
    val status: String = "pending" // "pending", "sent", "failed"
)

@Entity(tableName = "alert_rules")
data class AlertRuleEntity(
    @PrimaryKey val id: String, // "$deviceId-$fieldId"
    val deviceId: String,
    val fieldId: String,
    val label: String,
    val aboveValue: Double? = null,
    val belowValue: Double? = null,
    val severity: String = "warning", // "info", "warning", "critical"
    val isActive: Boolean = true
)

@Entity(tableName = "alert_history")
data class AlertHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val deviceId: String,
    val deviceName: String,
    val fieldId: String,
    val fieldLabel: String,
    val value: Double,
    val thresholdValue: Double,
    val condition: String, // "above 80.0" | "below 15.0"
    val severity: String, // "info" | "warning" | "critical"
    val timestamp: Long = System.currentTimeMillis(),
    val isAcknowledged: Boolean = false
)

@Entity(tableName = "connection_profiles")
data class ConnectionProfileEntity(
    @PrimaryKey val id: String, // Short unique profile ID
    val name: String,
    val protocol: String, // "MQTT", "HTTP_POLL", "LOCAL_DEV"
    val host: String,
    val port: Int,
    val topicOrPath: String,
    val pollingIntervalSec: Int = 5,
    val username: String = "",
    val isActive: Boolean = true
)
