package com.drdisagree.teledrive.core.update

import com.drdisagree.teledrive.BuildConfig
import org.koin.androidx.workmanager.dsl.workerOf
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.module

val updateModule = module {
    single { UpdateChecker(BuildConfig.VERSION_NAME, AppLinks.ANDROID_PROJECT, checkOnForeground = true) }
    singleOf(::UpdateNotices)
    singleOf(::UpdateNotificationDispatcher)
    workerOf(::UpdateCheckWorker)
    workerOf(::UpdateDownloadWorker)
}
