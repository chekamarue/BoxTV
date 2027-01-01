package com.boxtv.di

import com.boxtv.features.update.BoxTVUpdateManager
import com.boxtv.features.update.UpdatePrefs
import com.boxtv.core.network.ProbingConnectivityObserver
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.singleOf
import org.koin.core.module.dsl.viewModelOf
import com.boxtv.features.more.MoreCountsViewModel
import org.koin.dsl.module
import com.boxtv.features.customize.CustomizeItemsViewModel
import com.boxtv.features.customize.CustomizeViewModel
import com.boxtv.features.downloads.DownloadsViewModel
import com.boxtv.features.epg.EpgViewModel
import tv.own.owntv.core.content.SearchReader
import tv.own.owntv.core.home.HomeFeedReader
import tv.own.owntv.core.live.GuideReader
import com.boxtv.features.home.HomeViewModel
import com.boxtv.features.live.LiveViewModel
import com.boxtv.features.movies.MovieViewModel
import com.boxtv.features.profiles.ProfileGateSessionViewModel
import com.boxtv.features.profiles.ProfilesViewModel
import com.boxtv.features.search.SearchViewModel
import com.boxtv.features.series.SeriesViewModel
import com.boxtv.features.settings.AdultFilterPrefs
import com.boxtv.features.settings.LocalSyncViewModel
import com.boxtv.features.settings.BackupViewModel
import com.boxtv.features.settings.DeleteSubtitlesViewModel
import com.boxtv.features.settings.EpgSourcesViewModel
import com.boxtv.features.settings.HomeSettingsViewModel
import com.boxtv.features.settings.LanguageSettingsViewModel
import com.boxtv.features.settings.OpenSubtitlesViewModel
import com.boxtv.features.settings.SettingsViewModel
import com.boxtv.features.setup.SetupViewModel
import com.boxtv.features.shell.ShellViewModel
import com.boxtv.features.subtitles.SubtitleSearchViewModel

/**
 * Root Koin module. Each feature will contribute its own bindings as the app grows;
 * for now this wires settings persistence and the shell view model.
 *
 * ViewModels are bound with `viewModelOf(::X)` constructor references, never positional `get()`
 * lists: with 15-23 parameters, a positional list only has to *count* right, so inserting or
 * reordering two same-typed parameters would silently swap two dependencies at runtime with no
 * compile error and no Koin error. A constructor reference binds by the declared constructor, so
 * reordering is safe and a missing binding fails immediately, naming the type.
 */
val appModule = module {
    viewModelOf(::ShellViewModel)
    // Global "Hide adult content" switch (BoxTV-owned; default ON). Injected into every content VM
    // so its flows re-filter the lists the moment the toggle flips.
    single { AdultFilterPrefs(androidContext()) }
    // Re-binds core's ConnectivityObserver (core's DataModule registers its own first; this later
    // definition wins in Koin). The override probes when the network claims INTERNET without the
    // platform's VALIDATED flag — TVs whose connectivity check never completed were refused every
    // import as "offline" over a working connection. See ProbingConnectivityObserver.
    single<tv.own.owntv.core.network.ConnectivityObserver> { ProbingConnectivityObserver(androidContext()) }
    // Home's rails are core's, shared with the phone app; the view model only decorates them.
    singleOf(::GuideReader)
    singleOf(::SearchReader)
    singleOf(::HomeFeedReader)
    viewModelOf(::HomeViewModel)
    viewModelOf(::SetupViewModel)
    // 23 constructor parameters — past the highest arity Koin's `*Of` DSL generates, so this one
    // binding stays explicit, like SettingsViewModel below. Named arguments keep it safe: reordering
    // the constructor is safe, and adding a parameter is a compile error here, not a mis-wired dep.
    viewModel {
        LiveViewModel(
            appContext = androidContext(),
            channelDao = get(),
            categoryDao = get(),
            favoriteDao = get(),
            historyDao = get(),
            userDataWriter = get(),
            profileDao = get(),
            sourceDao = get(),
            settings = get(),
            adultFilterPrefs = get(),
            xtreamClient = get(),
            customize = get(),
            launcherIntegrationRepository = get(),
            epgDao = get(),
            epgSourceStore = get(),
            player = get(),
            previewEngine = get(),
            forceMpvStore = get(),
            contentOrderDao = get(),
            customCategoryDao = get(),
            streamUrlResolver = get(),
            epgRepository = get(),
            externalPlayerLauncher = get(),
        )
    }
    viewModelOf(::MovieViewModel)
    viewModelOf(::SeriesViewModel)
    viewModelOf(::SearchViewModel)
    viewModelOf(::ProfilesViewModel)
    // Activity-scoped session state for the profile gate (configuration-only retention, no saved
    // state — see ProfileGateSessionViewModel).
    viewModelOf(::ProfileGateSessionViewModel)
    // 24 constructor parameters — past the highest arity Koin's `*Of` DSL generates, so this one
    // binding stays explicit. Named arguments give it the same guarantee viewModelOf gives the rest:
    // reordering the constructor is safe, and adding a parameter is a compile error here, not a
    // silently mis-wired dependency at runtime.
    viewModel {
        SettingsViewModel(
            profileDao = get(),
            sourceDao = get(),
            sourceRepository = get(),
            settings = get(),
            adultFilterPrefs = get(),
            connectivity = get(),
            epgDao = get(),
            importFinalizer = get(),
            channelDao = get(),
            categoryDao = get(),
            customizationStore = get(),
            navVisibility = get(),
            userDataWriter = get(),
            epgRepository = get(),
            epgSourceStore = get(),
            launcherIntegrationRepository = get(),
            catalogSyncScheduler = get(),
            okHttpClient = get(),
            metadataProvider = get(),
            metadataRepository = get(),
            metadataBudget = get(),
            stalkerAuth = get(),
            stalkerClient = get(),
            xtreamClient = get(),
            sourceTester = get(),
            companion = get(),
            vodEngineStore = get(),
            playbackPrefs = get(),
        )
    }
    viewModelOf(::LocalSyncViewModel)
    viewModelOf(::HomeSettingsViewModel)
    viewModelOf(::LanguageSettingsViewModel)
    viewModelOf(::OpenSubtitlesViewModel)
    viewModelOf(::DeleteSubtitlesViewModel)
    viewModelOf(::SubtitleSearchViewModel)
    viewModelOf(::DownloadsViewModel)
    viewModelOf(::EpgViewModel)
    viewModelOf(::CustomizeViewModel)
    viewModelOf(::CustomizeItemsViewModel)
    viewModelOf(::BackupViewModel)
    viewModelOf(::EpgSourcesViewModel)
    // The counts the More rows and the Favourites / History tabs carry.
    viewModelOf(::MoreCountsViewModel)
    // BoxTV in-app updates (chekamarue/BoxTV releases) — replaces core UpdateManager for all app callers.
    single { UpdatePrefs(androidContext()) }
    single { BoxTVUpdateManager(androidContext(), get(), get()) }
}
