package com.verbum.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "prayers",
    indices = [Index("category"), Index("seasonRecommendation")],
)
data class PrayerEntity(
    @PrimaryKey val id: String,
    val title: String,
    val category: String, // "novena", "rosary", "devotion", "morning", "evening", "saints"
    val text: String,
    val latinText: String? = null,
    val seasonRecommendation: String? = null, // liturgical season affinity
    val orderIndex: Int = 0,
    @ColumnInfo(defaultValue = "'[]'")
    val themesJson: String = "[]",
    @ColumnInfo(defaultValue = "'[]'")
    val scriptureBooksJson: String = "[]",
    @ColumnInfo(defaultValue = "'[]'")
    val novenaDaysJson: String = "[]",
    @ColumnInfo(defaultValue = "'[]'")
    val rosaryMysteriesJson: String = "[]",
    val feastMonth: Int? = null,
    val feastDay: Int? = null,
    val source: String? = null,
)
