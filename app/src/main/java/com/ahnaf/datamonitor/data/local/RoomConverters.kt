package com.ahnaf.datamonitor.data.local

import androidx.room.TypeConverter

class RoomConverters {
    @TypeConverter
    fun fromConnectionType(value: ConnectionType): String = value.name

    @TypeConverter
    fun toConnectionType(value: String): ConnectionType = ConnectionType.valueOf(value)
}
