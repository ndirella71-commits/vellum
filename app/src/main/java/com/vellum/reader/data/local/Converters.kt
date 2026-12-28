package com.vellum.reader.data.local

import androidx.room.TypeConverter

/** Room type converters. Kept deliberately simple and stable across schema versions. */
class Converters {
    @TypeConverter
    fun fromStringList(value: List<String>?): String = value.orEmpty().joinToString(SEPARATOR)

    @TypeConverter
    fun toStringList(value: String?): List<String> =
        if (value.isNullOrEmpty()) emptyList() else value.split(SEPARATOR)

    companion object {
        private const val SEPARATOR = "\u001F"
    }
}
