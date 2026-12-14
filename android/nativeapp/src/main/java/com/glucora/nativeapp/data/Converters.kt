package com.glucora.nativeapp.data

import androidx.room.TypeConverter

/** Stores list fields as comma-separated TEXT columns. */
class Converters {

    @TypeConverter
    fun stringToStringList(value: String?): List<String>? =
        if (value.isNullOrBlank()) {
            emptyList()
        } else {
            value.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        }

    @TypeConverter
    fun stringListToString(value: List<String>?): String? = value?.joinToString(",")

    @TypeConverter
    fun stringToIntList(value: String?): List<Int>? =
        if (value.isNullOrBlank()) {
            emptyList()
        } else {
            value.split(',').mapNotNull { it.trim().toIntOrNull() }
        }

    @TypeConverter
    fun intListToString(value: List<Int>?): String? = value?.joinToString(",")
}
