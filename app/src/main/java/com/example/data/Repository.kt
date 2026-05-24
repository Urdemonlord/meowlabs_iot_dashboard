package com.example.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.random.Random

class DeviceRepository(
    private val context: Context,
    private val database: AppDatabase
) {
    private val deviceDao = database.deviceDao()
    private val telemetryDao = database.telemetryDao()
    private val pendingCommandDao = database.pendingCommandDao()
    private val alertRuleDao = database.alertRuleDao()
    private val alertHistoryDao = database.alertHistoryDao()
    private val connectionProfileDao = database.connectionProfileDao()

    private val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
    private val fieldsType = Types.newParameterizedType(List::class.java, JsonField::class.java)
    private val jsonAdapter = moshi.adapter<List<JsonField>>(fieldsType)

    // Flow observations
    val allDevices: Flow<List<DeviceEntity>> = deviceDao.getAllDevicesFlow()
    val hiddenDevices: Flow<List<DeviceEntity>> = deviceDao.getHiddenDevicesFlow()
    val alertHistory: Flow<List<AlertHistoryEntity>> = alertHistoryDao.getAlertHistoryFlow()
    val connectionProfiles: Flow<List<ConnectionProfileEntity>> = connectionProfileDao.getAllProfilesFlow()
    val pendingCommands: Flow<List<PendingCommandEntity>> = pendingCommandDao.getPendingCommandsFlow()
    val alertRules: Flow<List<AlertRuleEntity>> = alertRuleDao.getAllAlertRulesFlow()

    // Simulation scope
    private var simulationJob: Job? = null
    private val repositoryScope = CoroutineScope(Dispatchers.IO + Job())

    init {
        // Build notification channel for system alerts
        createNotificationChannel()

        // Prepopulate database with default rich MVP IoT devices if empty
        repositoryScope.launch {
            if (deviceDao.getAllDevicesFlow().first().isEmpty()) {
                prepopulateDefaults()
            }
            startTelemetrySimulation()
        }
    }

    // ==========================================
    // SEEDING AND PREPOPULATION
    // ==========================================

    private suspend fun prepopulateDefaults() {
        // 1. Devices
        val devices = listOf(
            DeviceEntity(
                deviceId = "boiler-room-01",
                deviceName = "Boiler Room HVAC",
                deviceType = "HVAC / Temp Monitor",
                location = "Building A / Floor 2",
                lastSeen = System.currentTimeMillis(),
                status = "online",
                groupId = "Boiler Room",
                fieldsJson = jsonAdapter.toJson(
                    listOf(
                        JsonField(
                            field_id = "temp_c",
                            label = "Boiler Temperature",
                            widget_type = "gauge",
                            value = 74.2,
                            unit = "°C",
                            value_range = JsonValueRange(0.0, 120.0),
                            thresholds = listOf(
                                JsonThreshold("warning", above = 80.0),
                                JsonThreshold("critical", above = 100.0)
                            )
                        ),
                        JsonField(
                            field_id = "humidity",
                            label = "Relative Humidity",
                            widget_type = "bar",
                            value = 62.0,
                            unit = "%",
                            value_range = JsonValueRange(0.0, 100.0)
                        ),
                        JsonField(
                            field_id = "fan_speed",
                            label = "Exhaust Fan Level",
                            widget_type = "numeric",
                            value = 450.0,
                            unit = "RPM"
                        ),
                        JsonField(
                            field_id = "purge_valve",
                            label = "Safety Purge Valve",
                            widget_type = "toggle",
                            value = 0.0 // OFF
                        )
                    )
                ),
                isPinned = true
            ),
            DeviceEntity(
                deviceId = "board-001",
                deviceName = "Main Distribution Board",
                deviceType = "Power Meter",
                location = "Main Power Intake",
                lastSeen = System.currentTimeMillis(),
                status = "online",
                groupId = "Power Grid",
                fieldsJson = jsonAdapter.toJson(
                    listOf(
                        JsonField(
                            field_id = "voltage",
                            label = "Voltage Ph A",
                            widget_type = "numeric",
                            value = 231.4,
                            unit = "V"
                        ),
                        JsonField(
                            field_id = "current",
                            label = "Total Current",
                            widget_type = "sparkline",
                            value = 12.8,
                            unit = "A",
                            value_range = JsonValueRange(0.0, 50.0),
                            thresholds = listOf(
                                JsonThreshold("warning", above = 40.0)
                            )
                        ),
                        JsonField(
                            field_id = "active_power",
                            label = "Active Power",
                            widget_type = "gauge",
                            value = 2.96,
                            unit = "kW",
                            value_range = JsonValueRange(0.0, 20.0)
                        )
                    )
                ),
                isPinned = true
            ),
            DeviceEntity(
                deviceId = "vehicle-07",
                deviceName = "Delivery Vehicle 7",
                deviceType = "GPS Tracker",
                location = "In-Transit Route 3",
                lastSeen = System.currentTimeMillis(),
                status = "online",
                groupId = "Logistics Logistics Logistics",
                fieldsJson = jsonAdapter.toJson(
                    listOf(
                        JsonField(
                            field_id = "speed",
                            label = "Velocity Speed",
                            widget_type = "numeric",
                            value = 48.0,
                            unit = "km/h",
                            value_range = JsonValueRange(0.0, 150.0),
                            thresholds = listOf(
                                JsonThreshold("warning", above = 100.0)
                            )
                        ),
                        JsonField(
                            field_id = "fuel",
                            label = "Fuel Reservoir",
                            widget_type = "bar",
                            value = 73.0,
                            unit = "%",
                            value_range = JsonValueRange(0.0, 100.0),
                            thresholds = listOf(
                                JsonThreshold("warning", below = 15.0)
                            )
                        ),
                        JsonField(
                            field_id = "gps_location",
                            label = "Vehicle Map Position",
                            widget_type = "map_pin",
                            map_lat = 40.7128,
                            map_lng = -74.0060,
                            string_value = "Route 66, Section B"
                        )
                    )
                )
            ),
            DeviceEntity(
                deviceId = "server-climate",
                deviceName = "Server Room Climate Node",
                deviceType = "Air Quality Monitor",
                location = "IT Backplane Mainframe",
                lastSeen = System.currentTimeMillis(),
                status = "online",
                groupId = "Server Room",
                fieldsJson = jsonAdapter.toJson(
                    listOf(
                        JsonField(
                            field_id = "cpu_temp",
                            label = "CPU Temperature",
                            widget_type = "gauge",
                            value = 42.1,
                            unit = "°C",
                            value_range = JsonValueRange(0.0, 95.0),
                            thresholds = listOf(
                                JsonThreshold("warning", above = 65.0),
                                JsonThreshold("critical", above = 80.0)
                            )
                        ),
                        JsonField(
                            field_id = "heat_matrix",
                            label = "Cabinet Heatmap Array",
                            widget_type = "heatmap",
                            value = 1.0 // Activates 2D thermal simulation visualization
                        ),
                        JsonField(
                            field_id = "event_logs",
                            label = "Climate Diagnostics Feed",
                            widget_type = "log_feed",
                            string_value = "System started safely;Climate controls initialized;All metrics within baseline bounds"
                        )
                    )
                )
            )
        )

        for (device in devices) {
            deviceDao.insertDevice(device)
            // Save starting telemetry
            val fields = jsonAdapter.fromJson(device.fieldsJson) ?: emptyList()
            for (field in fields) {
                if (field.value != null && field.widget_type != "toggle") {
                    telemetryDao.insertTelemetry(
                        TelemetryEntity(
                            deviceId = device.deviceId,
                            fieldId = field.field_id,
                            value = field.value,
                            timestamp = System.currentTimeMillis() - 60000
                        )
                    )
                }
            }
        }

        // 2. Connection profiles
        val connection = ConnectionProfileEntity(
            id = "mqtt-default",
            name = "Staging Broker EMQX",
            protocol = "MQTT 5.0",
            host = "broker.hivemq.com",
            port = 1883,
            topicOrPath = "facility/sensors/#",
            pollingIntervalSec = 2,
            isActive = true
        )
        connectionProfileDao.insertProfile(connection)

        // 3. Simple threshold warning rules (User configurable rules on top of descriptor thresholds)
        alertRuleDao.insertAlertRule(
            AlertRuleEntity(
                id = "boiler-room-01-temp_c",
                deviceId = "boiler-room-01",
                fieldId = "temp_c",
                label = "Boiler Temp Safety Rule",
                aboveValue = 90.0,
                severity = "critical",
                isActive = true
            )
        )
    }

    // ==========================================
    // EXPORTS & IMPORTS
    // ==========================================

    suspend fun importDeviceFromJson(json: String): Boolean = withContext(Dispatchers.IO) {
        return@withContext try {
            val deviceAdapter = moshi.adapter(JsonDevice::class.java)
            val parsed = deviceAdapter.fromJson(json) ?: return@withContext false

            val deviceFields = parsed.fields.map { field ->
                JsonField(
                    field_id = field.field_id,
                    label = field.label,
                    widget_type = field.widget_type,
                    value = field.value,
                    string_value = field.string_value,
                    map_lat = field.map_lat,
                    map_lng = field.map_lng,
                    unit = field.unit,
                    value_range = field.value_range,
                    thresholds = field.thresholds
                )
            }

            val entity = DeviceEntity(
                deviceId = parsed.device_id,
                deviceName = parsed.device_name,
                deviceType = parsed.device_type,
                location = parsed.location ?: "Imported / Local",
                lastSeen = System.currentTimeMillis(),
                status = parsed.status ?: "online",
                groupId = parsed.device_type.replace("_", " ").capitalize(),
                fieldsJson = jsonAdapter.toJson(deviceFields)
            )

            deviceDao.insertDevice(entity)

            // Trigger initial telemetry seed
            for (field in deviceFields) {
                if (field.value != null) {
                    telemetryDao.insertTelemetry(
                        TelemetryEntity(
                            deviceId = parsed.device_id,
                            fieldId = field.field_id,
                            value = field.value,
                            timestamp = System.currentTimeMillis()
                        )
                    )
                }
            }
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    suspend fun exportTelemetryToCsv(): Uri? = withContext(Dispatchers.IO) {
        return@withContext try {
            val telemetryList = telemetryDao.getAllTelemetryList()
            if (telemetryList.isEmpty()) return@withContext null

            // Build CSV file inside external cache/files folder
            val csvFile = File(context.cacheDir, "telemetry_export_${System.currentTimeMillis()}.csv")
            csvFile.bufferedWriter().use { writer ->
                writer.write("Timestamp,DeviceID,FieldID,Value\n")
                for (item in telemetryList) {
                    writer.write("${item.timestamp},${item.deviceId},${item.fieldId},${item.value}\n")
                }
            }

            // Return Uri using FileProvider (for simplicity, we return shared Uri or native path)
            // To pass through sharing intent, sharing the text is simpler or standard file sharing works.
            Uri.fromFile(csvFile)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    // ==========================================
    // ACTION HELPERS / STATE MUTATIONS
    // ==========================================

    suspend fun togglePinState(deviceId: String, isCurrentlyPinned: Boolean) {
        deviceDao.updatePinnedState(deviceId, !isCurrentlyPinned)
    }

    suspend fun hideDevice(deviceId: String) {
        deviceDao.updateHiddenState(deviceId, true)
    }

    suspend fun unhideDevice(deviceId: String) {
        deviceDao.updateHiddenState(deviceId, false)
    }

    suspend fun deleteDevice(deviceId: String) {
        deviceDao.deleteDevice(deviceId)
        telemetryDao.clearDeviceTelemetry(deviceId)
    }

    fun getTelemetryFlow(deviceId: String, fieldId: String): Flow<List<TelemetryEntity>> {
        return telemetryDao.getTelemetryFlow(deviceId, fieldId)
    }

    suspend fun addProfile(profile: ConnectionProfileEntity) {
        connectionProfileDao.insertProfile(profile)
    }

    suspend fun removeProfile(id: String) {
        connectionProfileDao.deleteProfile(id)
    }

    suspend fun addAlertRule(rule: AlertRuleEntity) {
        alertRuleDao.insertAlertRule(rule)
    }

    suspend fun removeAlertRule(id: String) {
        alertRuleDao.deleteAlertRule(id)
    }

    suspend fun acknowledgeAlert(id: Long) {
        alertHistoryDao.acknowledgeAlert(id)
    }

    suspend fun acknowledgeAllAlerts() {
        alertHistoryDao.acknowledgeAllAlerts()
    }

    suspend fun clearAlertHistory() {
        alertHistoryDao.clearAllAlerts()
    }

    // ==========================================
    // OUTBOUND COMMANDS ENGINE
    // ==========================================

    suspend fun sendDeviceCommand(deviceId: String, fieldId: String, newValue: Double) {
        val command = PendingCommandEntity(
            deviceId = deviceId,
            fieldId = fieldId,
            commandValue = newValue,
            status = "pending"
        )
        // Store in Queue (Room database offline-first cache)
        pendingCommandDao.insertCommand(command)

        // Optimistically update device model state immediately in UI
        updateDeviceFieldInMemory(deviceId, fieldId, newValue)

        // Trigger safe out-of-band delivery worker imitation
        repositoryScope.launch {
            delay(1000) // Imitate cellular transmission latency
            val activeCommandList = pendingCommandDao.getPendingCommandsList()
            val savedCommand = activeCommandList.find { it.deviceId == deviceId && it.fieldId == fieldId && it.status == "pending" }
            if (savedCommand != null) {
                // If profiles are disabled or simulating offline, we can let it time out, but here we process:
                pendingCommandDao.deleteCommand(savedCommand.id)

                // Confirm state permanently
                updateDeviceFieldInMemory(deviceId, fieldId, newValue, isConfirmed = true)
            }
        }
    }

    private suspend fun updateDeviceFieldInMemory(
        deviceId: String,
        fieldId: String,
        value: Double,
        isConfirmed: Boolean = false
    ) {
        val device = deviceDao.getDeviceById(deviceId) ?: return
        val fields = (jsonAdapter.fromJson(device.fieldsJson) ?: emptyList()).toMutableList()
        val index = fields.indexOfFirst { it.field_id == fieldId }
        if (index != -1) {
            val original = fields[index]
            fields[index] = original.copy(
                value = value,
                string_value = if (original.widget_type == "toggle") "" else original.string_value
            )
            deviceDao.insertDevice(
                device.copy(
                    fieldsJson = jsonAdapter.toJson(fields),
                    lastSeen = System.currentTimeMillis()
                )
            )
        }
    }

    // ==========================================
    // REAL-TIME STREAMING TELEMETRY SIMULATOR
    // ==========================================

    private fun startTelemetrySimulation() {
        simulationJob?.cancel()
        simulationJob = repositoryScope.launch {
            var step = 0
            while (isActive) {
                // Fetch profiles to check connection. If no active connection profiling, skip updates.
                val activeProfiles = connectionProfileDao.getAllProfilesFlow().first()
                val isOnline = activeProfiles.any { it.isActive }

                if (isOnline) {
                    val devices = deviceDao.getAllDevicesFlow().first()
                    for (device in devices) {
                        val fields = (jsonAdapter.fromJson(device.fieldsJson) ?: emptyList()).toMutableList()
                        var fieldsUpdated = false

                        for (i in fields.indices) {
                            val f = fields[i]
                            val rangeMin = f.value_range?.min ?: 0.0
                            val rangeMax = f.value_range?.max ?: 100.0

                            when (f.widget_type) {
                                "gauge", "sparkline", "numeric" -> {
                                    if (f.field_id == "purge_valve" || f.field_id == "fan_speed") continue

                                    // Create Brownian mathematical progression
                                    val currentVal = f.value ?: ((rangeMax + rangeMin) / 2.0)
                                    val delta = Random.nextDouble(-1.5, 1.5)
                                    var newVal = currentVal + delta

                                    // Oscillate temperature specifically to test thresholds easily
                                    if (f.field_id == "temp_c") {
                                        val wave = Math.sin(step * 0.15) * 20.0
                                        newVal = 75.0 + wave + Random.nextDouble(-0.5, 0.5)
                                    }

                                    // Bound value
                                    if (newVal < rangeMin) newVal = rangeMin
                                    if (newVal > rangeMax) newVal = rangeMax

                                    // Round to 1 decimal
                                    newVal = Math.round(newVal * 10.0) / 10.0

                                    // Save new reading to device list
                                    fields[i] = f.copy(value = newVal)
                                    fieldsUpdated = true

                                    // Append database telemetry series point
                                    telemetryDao.insertTelemetry(
                                        TelemetryEntity(
                                            deviceId = device.deviceId,
                                            fieldId = f.field_id,
                                            value = newVal,
                                            timestamp = System.currentTimeMillis()
                                        )
                                    )

                                    // Evaluate safety limits
                                    checkSensorThresholdAlerts(device, f, newVal)
                                }
                                "bar" -> {
                                    val currentVal = f.value ?: 50.0
                                    val delta = if (f.field_id == "fuel") -0.2 else Random.nextDouble(-1.0, 1.0)
                                    var newVal = currentVal + delta
                                    if (newVal < rangeMin) newVal = rangeMax // fuel loop refill
                                    if (newVal > rangeMax) newVal = rangeMax
                                    newVal = Math.round(newVal * 10.0) / 10.0

                                    fields[i] = f.copy(value = newVal)
                                    fieldsUpdated = true

                                    telemetryDao.insertTelemetry(
                                        TelemetryEntity(
                                            deviceId = device.deviceId,
                                            fieldId = f.field_id,
                                            value = newVal,
                                            timestamp = System.currentTimeMillis()
                                        )
                                    )
                                    checkSensorThresholdAlerts(device, f, newVal)
                                }
                                "map_pin" -> {
                                    // Softly increment geo coordinates
                                    val lat = f.map_lat ?: 40.7128
                                    val lng = f.map_lng ?: -74.0060
                                    val newLat = lat + Random.nextDouble(-0.0003, 0.0003)
                                    val newLng = lng + Random.nextDouble(-0.0003, 0.0003)
                                    fields[i] = f.copy(
                                        map_lat = newLat,
                                        map_lng = newLng,
                                        string_value = "Grid Row X-${(newLat * 1000).toInt() % 100}, Lat: ${String.format("%.4f", newLat)}"
                                    )
                                    fieldsUpdated = true
                                }
                                "log_feed" -> {
                                    // Append diagnosis logs periodically
                                    if (step % 5 == 0) {
                                        val logs = (f.string_value ?: "").split(";").toMutableList()
                                        val messages = listOf(
                                            "Acoustic hum calibrated",
                                            "Grid shunt check satisfied",
                                            "Telemetry buffer drained",
                                            "Sensor diagnostics optimal",
                                            "Phase balance stabilized",
                                            "Compressor active cycle OK"
                                        )
                                        logs.add(0, "[LOG] " + messages.random())
                                        if (logs.size > 8) logs.removeAt(logs.size - 1)
                                        fields[i] = f.copy(string_value = logs.joinToString(";"))
                                        fieldsUpdated = true
                                    }
                                }
                            }
                        }

                        if (fieldsUpdated) {
                            deviceDao.insertDevice(
                                device.copy(
                                    fieldsJson = jsonAdapter.toJson(fields),
                                    lastSeen = System.currentTimeMillis()
                                )
                            )
                        }
                    }

                    // Prune data over 7 days to preserve memory footprint (Sec 5.7)
                    val cutoff = System.currentTimeMillis() - (7L * 24 * 60 * 60 * 1000)
                    telemetryDao.pruneOldTelemetry(cutoff)
                }

                step++
                delay(1200) // Real-time telemetry feed refresh rates
            }
        }
    }

    // ==========================================
    // NOTIFICATIONS & BREACH AUDITOR
    // ==========================================

    private suspend fun checkSensorThresholdAlerts(
        device: DeviceEntity,
        field: JsonField,
        value: Double
    ) {
        // A. Check Descriptor Specific thresholds
        field.thresholds?.forEach { threshold ->
            var isBreached = false
            var conditionStr = ""

            if (threshold.above != null && value > threshold.above) {
                isBreached = true
                conditionStr = "above ${threshold.above}${field.unit ?: ""}"
            } else if (threshold.below != null && value < threshold.below) {
                isBreached = true
                conditionStr = "below ${threshold.below}${field.unit ?: ""}"
            }

            if (isBreached) {
                triggerAndSaveAlert(device, field, value, threshold.level, conditionStr, threshold.above ?: threshold.below ?: 0.0)
            }
        }

        // B. Check user defined custom alert rules
        val activeUserRules = alertRuleDao.getRulesForDevice(device.deviceId)
        activeUserRules.forEach { rule ->
            if (rule.fieldId == field.field_id && rule.isActive) {
                var isBreached = false
                var conditionStr = ""
                var limitVal = 0.0

                if (rule.aboveValue != null && value > rule.aboveValue) {
                    isBreached = true
                    conditionStr = "above ${rule.aboveValue}${field.unit ?: ""}"
                    limitVal = rule.aboveValue
                } else if (rule.belowValue != null && value < rule.belowValue) {
                    isBreached = true
                    conditionStr = "below ${rule.belowValue}${field.unit ?: ""}"
                    limitVal = rule.belowValue
                }

                if (isBreached) {
                    triggerAndSaveAlert(device, field, value, rule.severity, conditionStr + " (user rule)", limitVal)
                }
            }
        }
    }

    private suspend fun triggerAndSaveAlert(
        device: DeviceEntity,
        field: JsonField,
        value: Double,
        severity: String,
        condition: String,
        limitVal: Double
    ) {
        // Prevent massive repetitive logs in database by auditing last logged alert for this device-field
        val history = alertHistoryDao.getAlertHistoryFlow().first()
        val matchRecent = history.take(5).find {
            it.deviceId == device.deviceId &&
            it.fieldId == field.field_id &&
            System.currentTimeMillis() - it.timestamp < 30000 // Limit alert spamming interval to 30s
        }

        if (matchRecent == null) {
            val alert = AlertHistoryEntity(
                deviceId = device.deviceId,
                deviceName = device.deviceName,
                fieldId = field.field_id,
                fieldLabel = field.label,
                value = value,
                thresholdValue = limitVal,
                condition = condition,
                severity = severity,
                timestamp = System.currentTimeMillis()
            )
            alertHistoryDao.insertAlert(alert)
            showSystemNotification(alert)
        }
    }

    private fun showSystemNotification(alert: AlertHistoryEntity) {
        val title = "Alert: ${alert.deviceName} [${alert.severity.uppercase()}]"
        val message = "${alert.fieldLabel} is currently ${alert.condition}: ${alert.value}"

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle(title)
            .setContentText(message)
            .setPriority(
                if (alert.severity == "critical") NotificationCompat.PRIORITY_HIGH
                else NotificationCompat.PRIORITY_DEFAULT
            )
            .setAutoCancel(true)

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(alert.id.toInt() + 1000, builder.build())
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channelName = "IoT Security Alerts Channel"
            val desc = "System fires urgent breaches from connected devices thresholds"
            val importance = NotificationManager.IMPORTANCE_HIGH
            val channel = NotificationChannel(CHANNEL_ID, channelName, importance).apply {
                description = desc
            }
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    companion object {
        private const val CHANNEL_ID = "iot_dashboard_alerts_channel"
    }
}
