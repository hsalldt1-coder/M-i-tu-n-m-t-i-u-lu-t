package com.example.data.local

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

@Entity(tableName = "unit_config")
data class UnitConfigEntity(
    @PrimaryKey val id: Int = 1,
    val battalionNumber: String,
    val companyNumber: String,
    val province: String,
    val compilerRole: String,
    val signerName: String
)

@Entity(tableName = "guidance_batches")
data class GuidanceBatchEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val month: Int,
    val year: Int,
    val baseCircularRef: String,
    val divisionPlanRef: String,
    val regimentGuideRef: String,
    val battalionNumber: String,
    val companyNumber: String,
    val province: String,
    val compilerRole: String,
    val signerName: String,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(
    tableName = "weekly_reports",
    foreignKeys = [
        ForeignKey(
            entity = GuidanceBatchEntity::class,
            parentColumns = ["id"],
            childColumns = ["batchId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("batchId")]
)
data class WeeklyReportEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val batchId: Long,
    val weekNumber: Int,
    val startDateStr: String,
    val endDateStr: String,
    val headerDateStr: String,
    val sessionDateStr: String,
    val lawDocumentTitle: String,
    val articleTitle: String,
    val articleBody: String,
    val attendanceCount: String,
    val isSupplementedByAi: Boolean,
    val needsVerification: Boolean,
    val verificationNote: String
)

data class BatchWithWeeks(
    @Embedded val batch: GuidanceBatchEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "batchId"
    )
    val weeks: List<WeeklyReportEntity>
)
