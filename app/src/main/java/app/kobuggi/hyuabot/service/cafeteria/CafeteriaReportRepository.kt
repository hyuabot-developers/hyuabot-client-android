package app.kobuggi.hyuabot.service.cafeteria

import android.content.Context
import app.kobuggi.hyuabot.CafeteriaReportsQuery
import app.kobuggi.hyuabot.ReportCafeteriaMenuMutation
import app.kobuggi.hyuabot.WithdrawCafeteriaMenuReportMutation
import app.kobuggi.hyuabot.fragment.CafeteriaMenuReportFields
import app.kobuggi.hyuabot.service.anonymousInstallationId
import app.kobuggi.hyuabot.type.CafeteriaMenuReportError
import app.kobuggi.hyuabot.type.CafeteriaMenuReportInput
import app.kobuggi.hyuabot.type.CafeteriaMenuReportKind
import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.api.Optional
import com.apollographql.cache.normalized.FetchPolicy
import com.apollographql.cache.normalized.fetchPolicy
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException

/** 제보를 보내거나 거두지 못한 까닭. */
enum class CafeteriaReportFailure { MenuNotFound, RateLimited, Failed }

/** 오늘 학식 메뉴 제보(GraphQL). 제보는 분마다 바뀌므로 늘 네트워크에서 받는다. */
interface CafeteriaReportRepository {
    /** 받지 못하면 null. */
    suspend fun fetchReports(campusId: Int): CafeteriaReports?

    /** [withdraw]면 내 제보를 거둔다. 성공하면 그 행의 새 상태를 준다. */
    suspend fun send(kind: CafeteriaReportKind, target: CafeteriaMenuReportTarget, withdraw: Boolean): Result<CafeteriaMenuReportSnapshot>
}

class CafeteriaReportException(val failure: CafeteriaReportFailure) : Exception(failure.name)

class ApolloCafeteriaReportRepository @Inject constructor(
    private val apolloClient: ApolloClient,
    @ApplicationContext private val context: Context,
) : CafeteriaReportRepository {
    private val installationId by lazy { anonymousInstallationId(context) }

    override suspend fun fetchReports(campusId: Int): CafeteriaReports? = try {
        val query = CafeteriaReportsQuery(campusId, Optional.present(installationId))
        apolloClient.query(query).fetchPolicy(FetchPolicy.NetworkOnly).execute().data?.cafeteriaReports?.let { data ->
            CafeteriaReports(
                date = data.date,
                // 같은 행이 두 번 오면 처음 것을 둔다(iOS와 같다).
                reports = data.reports.map { it.cafeteriaMenuReportFields }.reversed().associate { it.target() to it.snapshot() },
            )
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    override suspend fun send(kind: CafeteriaReportKind, target: CafeteriaMenuReportTarget, withdraw: Boolean): Result<CafeteriaMenuReportSnapshot> = try {
        val input = CafeteriaMenuReportInput(
            installationId = installationId,
            cafeteriaId = target.cafeteriaId,
            type = target.type,
            food = target.food,
            kind = CafeteriaMenuReportKind.safeValueOf(kind.rawValue),
        )
        val (report, error) = if (withdraw) {
            apolloClient.mutation(WithdrawCafeteriaMenuReportMutation(input)).execute().data?.withdrawCafeteriaMenuReport
                .let { it?.report?.cafeteriaMenuReportFields to it?.error }
        } else {
            apolloClient.mutation(ReportCafeteriaMenuMutation(input)).execute().data?.reportCafeteriaMenu
                .let { it?.report?.cafeteriaMenuReportFields to it?.error }
        }
        result(report?.snapshot(), error)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        Result.failure(CafeteriaReportException(CafeteriaReportFailure.Failed))
    }

    private fun CafeteriaMenuReportFields.target() = CafeteriaMenuReportTarget(cafeteriaId, type, food)

    private fun CafeteriaMenuReportFields.snapshot() = CafeteriaMenuReportSnapshot(
        soldOut = CafeteriaReportKindState(soldOut.visible, soldOut.confirmed, soldOut.count),
        changed = CafeteriaReportKindState(changed.visible, changed.confirmed, changed.count),
        mine = mine.mapNotNull { CafeteriaReportKind.of(it.rawValue) }.toSet(),
    )

    internal companion object {
        fun result(report: CafeteriaMenuReportSnapshot?, error: CafeteriaMenuReportError?): Result<CafeteriaMenuReportSnapshot> {
            if (report != null) return Result.success(report)
            val failure = when (error) {
                CafeteriaMenuReportError.MENU_NOT_FOUND -> CafeteriaReportFailure.MenuNotFound
                CafeteriaMenuReportError.RATE_LIMITED -> CafeteriaReportFailure.RateLimited
                else -> CafeteriaReportFailure.Failed
            }
            return Result.failure(CafeteriaReportException(failure))
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class CafeteriaReportRepositoryModule {
    @Binds
    @Singleton
    abstract fun bindCafeteriaReportRepository(impl: ApolloCafeteriaReportRepository): CafeteriaReportRepository
}
