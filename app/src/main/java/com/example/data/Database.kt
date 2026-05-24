package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.Flow

// ==========================================
// ROOM DAOS DEFINITION
// ==========================================

@Dao
interface DeviceDao {
    @Query("SELECT * FROM devices WHERE isHidden = 0 ORDER BY isPinned DESC, deviceName ASC")
    fun getAllDevicesFlow(): Flow<List<DeviceEntity>>

    @Query("SELECT * FROM devices WHERE isHidden = 1")
    fun getHiddenDevicesFlow(): Flow<List<DeviceEntity>>

    @Query("SELECT * FROM devices WHERE deviceId = :id")
    suspend fun getDeviceById(id: String): DeviceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDevice(device: DeviceEntity)

    @Query("UPDATE devices SET isPinned = :pinned WHERE deviceId = :id")
    suspend fun updatePinnedState(id: String, pinned: Boolean)

    @Query("UPDATE devices SET isHidden = :hidden WHERE deviceId = :id")
    suspend fun updateHiddenState(id: String, hidden: Boolean)

    @Query("DELETE FROM devices WHERE deviceId = :id")
    suspend fun deleteDevice(id: String)
}

@Dao
interface TelemetryDao {
    @Query("SELECT * FROM telemetry WHERE deviceId = :deviceId AND fieldId = :fieldId ORDER BY timestamp ASC")
    fun getTelemetryFlow(deviceId: String, fieldId: String): Flow<List<TelemetryEntity>>

    @Query("SELECT * FROM telemetry WHERE deviceId = :deviceId AND fieldId = :fieldId ORDER BY timestamp ASC")
    suspend fun getTelemetryList(deviceId: String, fieldId: String): List<TelemetryEntity>

    @Query("SELECT * FROM telemetry ORDER BY timestamp ASC")
    suspend fun getAllTelemetryList(): List<TelemetryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTelemetry(telemetry: TelemetryEntity)

    @Query("DELETE FROM telemetry WHERE timestamp < :cutoffTime")
    suspend fun pruneOldTelemetry(cutoffTime: Long)

    @Query("DELETE FROM telemetry WHERE deviceId = :deviceId")
    suspend fun clearDeviceTelemetry(deviceId: String)
}

@Dao
interface PendingCommandDao {
    @Query("SELECT * FROM pending_commands WHERE status = 'pending' ORDER BY timestamp ASC")
    fun getPendingCommandsFlow(): Flow<List<PendingCommandEntity>>

    @Query("SELECT * FROM pending_commands WHERE status = 'pending' ORDER BY timestamp ASC")
    suspend fun getPendingCommandsList(): List<PendingCommandEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCommand(command: PendingCommandEntity)

    @Query("UPDATE pending_commands SET status = :status WHERE id = :id")
    suspend fun updateCommandStatus(id: Long, status: String)

    @Query("DELETE FROM pending_commands WHERE id = :id")
    suspend fun deleteCommand(id: Long)
}

@Dao
interface AlertRuleDao {
    @Query("SELECT * FROM alert_rules")
    fun getAllAlertRulesFlow(): Flow<List<AlertRuleEntity>>

    @Query("SELECT * FROM alert_rules WHERE deviceId = :deviceId")
    suspend fun getRulesForDevice(deviceId: String): List<AlertRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAlertRule(rule: AlertRuleEntity)

    @Query("DELETE FROM alert_rules WHERE id = :id")
    suspend fun deleteAlertRule(id: String)
}

@Dao
interface AlertHistoryDao {
    @Query("SELECT * FROM alert_history ORDER BY timestamp DESC")
    fun getAlertHistoryFlow(): Flow<List<AlertHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAlert(alert: AlertHistoryEntity)

    @Query("UPDATE alert_history SET isAcknowledged = 1 WHERE id = :id")
    suspend fun acknowledgeAlert(id: Long)

    @Query("UPDATE alert_history SET isAcknowledged = 1")
    suspend fun acknowledgeAllAlerts()

    @Query("DELETE FROM alert_history")
    suspend fun clearAllAlerts()
}

@Dao
interface ConnectionProfileDao {
    @Query("SELECT * FROM connection_profiles")
    fun getAllProfilesFlow(): Flow<List<ConnectionProfileEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProfile(profile: ConnectionProfileEntity)

    @Query("DELETE FROM connection_profiles WHERE id = :id")
    suspend fun deleteProfile(id: String)
}

// ==========================================
// TYPE CONVERTERS
// ==========================================

class Converters {
    private val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
    private val fieldsType = Types.newParameterizedType(List::class.java, JsonField::class.java)
    private val jsonAdapter = moshi.adapter<List<JsonField>>(fieldsType)

    @TypeConverter
    fun fromFieldsList(value: List<JsonField>?): String {
        return jsonAdapter.toJson(value ?: emptyList())
    }

    @TypeConverter
    fun toFieldsList(value: String?): List<JsonField> {
        if (value.isNullOrEmpty()) return emptyList()
        return try {
            jsonAdapter.fromJson(value) ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }
    }
}

// ==========================================
// DATABASE DEF
// ==========================================

@Database(
    entities = [
        DeviceEntity::class,
        TelemetryEntity::class,
        PendingCommandEntity::class,
        AlertRuleEntity::class,
        AlertHistoryEntity::class,
        ConnectionProfileEntity::class
    ],
    version = 1,
    exportSchema = false
)
@androidx.room.TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun deviceDao(): DeviceDao
    abstract fun telemetryDao(): TelemetryDao
    abstract fun pendingCommandDao(): PendingCommandDao
    abstract fun alertRuleDao(): AlertRuleDao
    abstract fun alertHistoryDao(): AlertHistoryDao
    abstract fun connectionProfileDao(): ConnectionProfileDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "iot_dashboard_db"
                ).fallbackToDestructiveMigration()
                 .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
