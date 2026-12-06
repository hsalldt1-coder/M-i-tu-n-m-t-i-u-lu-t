package com.example.data.local

import com.example.domain.model.CompilerRole
import com.example.domain.model.GuidanceBatch
import com.example.domain.model.UnitConfig
import com.example.domain.model.WeeklyLawDraft
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class LocalRepository(private val dao: LawAppDao) {

    val unitConfig: Flow<UnitConfig> = dao.observeUnitConfig().map { entity ->
        entity?.toDomain() ?: UnitConfig()
    }

    val allBatches: Flow<List<GuidanceBatch>> = dao.observeAllBatches().map { list ->
        list.map { it.toDomain() }
    }

    suspend fun saveUnitConfig(config: UnitConfig) {
        dao.upsertUnitConfig(config.toEntity())
    }

    suspend fun saveBatch(batch: GuidanceBatch): Long {
        val now = System.currentTimeMillis()
        val batchEntity = GuidanceBatchEntity(
            id = batch.id,
            month = batch.month,
            year = batch.year,
            baseCircularRef = batch.baseCircularRef,
            divisionPlanRef = batch.divisionPlanRef,
            regimentGuideRef = batch.regimentGuideRef,
            battalionNumber = batch.unitConfig.battalionNumber,
            companyNumber = batch.unitConfig.companyNumber,
            province = batch.unitConfig.province,
            compilerRole = batch.unitConfig.compilerRole.name,
            signerName = batch.unitConfig.signerName,
            createdAt = if (batch.id == 0L) now else batch.createdAt,
            updatedAt = now
        )
        val weekEntities = batch.weeks.sortedBy { it.weekNumber }.map { w ->
            WeeklyReportEntity(
                id = w.id,
                batchId = batch.id,
                weekNumber = w.weekNumber,
                startDateStr = w.startDateStr,
                endDateStr = w.endDateStr,
                headerDateStr = w.headerDateStr,
                sessionDateStr = w.sessionDateStr,
                lawDocumentTitle = w.lawDocumentTitle,
                articleTitle = w.articleTitle,
                articleBody = w.articleBody,
                attendanceCount = w.attendanceCount,
                isSupplementedByAi = w.isSupplementedByAi,
                needsVerification = w.needsVerification,
                verificationNote = w.verificationNote
            )
        }
        return dao.saveFullBatch(batchEntity, weekEntities)
    }

    suspend fun getBatchById(id: Long): GuidanceBatch? {
        return dao.getBatchById(id)?.toDomain()
    }

    suspend fun deleteBatch(id: Long) {
        dao.deleteBatchById(id)
    }

    private fun UnitConfigEntity.toDomain() = UnitConfig(
        battalionNumber = battalionNumber,
        companyNumber = companyNumber,
        province = province,
        compilerRole = CompilerRole.fromString(compilerRole),
        signerName = signerName
    )

    private fun UnitConfig.toEntity() = UnitConfigEntity(
        id = 1,
        battalionNumber = battalionNumber,
        companyNumber = companyNumber,
        province = province,
        compilerRole = compilerRole.name,
        signerName = signerName
    )

    private fun BatchWithWeeks.toDomain() = GuidanceBatch(
        id = batch.id,
        month = batch.month,
        year = batch.year,
        baseCircularRef = batch.baseCircularRef,
        divisionPlanRef = batch.divisionPlanRef,
        regimentGuideRef = batch.regimentGuideRef,
        unitConfig = UnitConfig(
            battalionNumber = batch.battalionNumber,
            companyNumber = batch.companyNumber,
            province = batch.province,
            compilerRole = CompilerRole.fromString(batch.compilerRole),
            signerName = batch.signerName
        ),
        weeks = weeks.sortedBy { it.weekNumber }.map { w ->
            WeeklyLawDraft(
                id = w.id,
                weekNumber = w.weekNumber,
                startDateStr = w.startDateStr,
                endDateStr = w.endDateStr,
                headerDateStr = w.headerDateStr,
                sessionDateStr = w.sessionDateStr,
                lawDocumentTitle = w.lawDocumentTitle,
                articleTitle = w.articleTitle,
                articleBody = w.articleBody,
                attendanceCount = w.attendanceCount,
                isSupplementedByAi = w.isSupplementedByAi,
                needsVerification = w.needsVerification,
                verificationNote = w.verificationNote
            )
        },
        createdAt = batch.createdAt,
        updatedAt = batch.updatedAt
    )
}
