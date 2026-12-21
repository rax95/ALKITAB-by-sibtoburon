package com.example.notifications

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.PedomanFetchResult
import com.example.data.PedomanHarianCache
import com.example.data.PedomanHarianRepository
import com.example.data.PedomanKuchingClock
import com.example.ui.i18n.AppLanguageManager
import kotlinx.coroutines.CancellationException
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Fetches today's Pedoman Harian devotional from https://pedomanharian.org/
 * every morning at 6:00 AM GMT+8 (Asia/Kuching) and schedules the next day's 6:00 AM cycle.
 */
class PedomanDailyRefreshWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val appContext = applicationContext
        AppLanguageManager.init(appContext)
        val todayKey = PedomanKuchingClock.todayDateKey()
        val lang = AppLanguageManager.current()

        return try {
            val result = PedomanHarianRepository.fetchDevotional(
                context = appContext,
                dateKey = todayKey,
                lang = lang,
                forceRefresh = true
            )
            when (result) {
                is PedomanFetchResult.Success -> {
                    PedomanHarianCache.markAutoRefreshCycleCompleted(
                        context = appContext,
                        cycleKey = PedomanKuchingClock.current6AmCycleKey()
                    )
                    PedomanDailyScheduler.scheduleNext6AmKuching(appContext, forceReplace = true)
                    Result.success()
                }
                is PedomanFetchResult.NotFoundOrError -> {
                    if (runAttemptCount < 3) {
                        Result.retry()
                    } else {
                        PedomanDailyScheduler.scheduleNext6AmKuching(appContext, forceReplace = true)
                        Result.success()
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            Log.w(TAG, "Ralat rangkaian muat semula Pedoman Harian 6:00 AM GMT+8: ${e.message}")
            if (runAttemptCount < 3) Result.retry() else Result.success()
        } catch (e: Exception) {
            Log.w(TAG, "Ralat muat semula Pedoman Harian: ${e.message}")
            PedomanDailyScheduler.scheduleNext6AmKuching(appContext, forceReplace = true)
            Result.success()
        }
    }

    companion object {
        private const val TAG = "PedomanDailyWorker"
    }
}

object PedomanDailyScheduler {
    private const val ONE_TIME_WORK_NAME = "pedoman_harian_daily_6am_kuching"
    private const val PERIODIC_WORK_NAME = "pedoman_harian_periodic_6am_kuching"

    fun ensureScheduled(context: Context) {
        val appContext = context.applicationContext ?: context
        scheduleNext6AmKuching(appContext, forceReplace = false)
        scheduleDailyPeriodicBackup(appContext)
    }

    fun scheduleNext6AmKuching(context: Context, forceReplace: Boolean) {
        val appContext = context.applicationContext ?: context
        val nextTargetCal = PedomanKuchingClock.nowCalendar().apply {
            val nowMs = timeInMillis
            set(java.util.Calendar.HOUR_OF_DAY, PedomanKuchingClock.DAILY_REFRESH_HOUR_24)
            set(java.util.Calendar.MINUTE, PedomanKuchingClock.DAILY_REFRESH_MINUTE)
            set(java.util.Calendar.SECOND, 15)
            set(java.util.Calendar.MILLISECOND, 0)
            if (timeInMillis <= nowMs + 5_000L) {
                add(java.util.Calendar.DAY_OF_MONTH, 1)
            }
        }
        val targetCycleKey = "${PedomanKuchingClock.formatDateKey(nextTargetCal)}@0600"
        val previouslyScheduledCycle = PedomanHarianCache.getScheduled6AmCycleKey(appContext)
        if (!forceReplace && previouslyScheduledCycle == targetCycleKey) {
            return
        }

        val delayMillis = PedomanKuchingClock.millisUntilNext6AmKuching()
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = OneTimeWorkRequestBuilder<PedomanDailyRefreshWorker>()
            .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
            .build()

        runCatching {
            WorkManager.getInstance(appContext).enqueueUniqueWork(
                ONE_TIME_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
            PedomanHarianCache.setScheduled6AmCycleKey(appContext, targetCycleKey)
        }
    }

    private fun scheduleDailyPeriodicBackup(context: Context) {
        val delayMillis = PedomanKuchingClock.millisUntilNext6AmKuching()
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val periodicRequest = PeriodicWorkRequestBuilder<PedomanDailyRefreshWorker>(
            24L,
            TimeUnit.HOURS,
            30L,
            TimeUnit.MINUTES
        )
            .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
            .build()

        runCatching {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                periodicRequest
            )
        }
    }
}
