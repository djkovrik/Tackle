package com.sedsoftware.tackle.root

import android.content.Context
import app.cash.sqldelight.db.SqlDriver
import com.arkivanov.decompose.ComponentContext
import com.arkivanov.essenty.instancekeeper.getOrCreateSimple
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.russhwolf.settings.Settings
import com.sedsoftware.tackle.database.DatabaseModule
import com.sedsoftware.tackle.database.DatabaseModuleDependencies
import com.sedsoftware.tackle.database.TackleDatabaseDriverFactory
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.domain.api.TacklePlatformTools
import com.sedsoftware.tackle.domain.api.TackleSettings
import com.sedsoftware.tackle.network.NetworkModule
import com.sedsoftware.tackle.network.NetworkModuleDependencies
import com.sedsoftware.tackle.root.integration.RootComponentDefault
import com.sedsoftware.tackle.settings.SettingsModule
import com.sedsoftware.tackle.settings.SettingsModuleDependencies
import com.sedsoftware.tackle.settings.SharedSettingsFactory
import org.publicvalue.multiplatform.oidc.appsupport.CodeAuthFlowFactory
import kotlin.coroutines.CoroutineContext

@Suppress("FunctionName")
fun RootComponentFactory(
    componentContext: ComponentContext,
    context: Context,
    platformTools: TacklePlatformTools,
    authFlowFactory: CodeAuthFlowFactory,
    dispatchers: TackleDispatchers,
    onSessionReady: (TackleSettings) -> Unit = {},
    onSessionEnded: (TackleSettings) -> Unit = {},
    onPostConfirmed: () -> Unit = {},
    onInitialSession: (Boolean) -> Unit = {},
): RootComponent {
    // Retained stores and the replacement Root must observe the same session generation.
    val settingsModule = componentContext.instanceKeeper.getOrCreateSimple {
        SettingsModule(
            dependencies = object : SettingsModuleDependencies {
                override val settings: Settings = SharedSettingsFactory(context.applicationContext)
            }
        )
    }

    with(settingsModule.settings) {
        onInitialSession(deletionStep == 0 && ownId.isNotBlank() && token.isNotBlank() && domainNormalized.isNotBlank())
    }

    val databaseModule = DatabaseModule(
        dependencies = object : DatabaseModuleDependencies {
            override val canWrite: () -> Boolean = { settingsModule.settings.deletionStep == 0 }
            override val driver: SqlDriver = TackleDatabaseDriverFactory(context)

            override val coroutineContext: CoroutineContext = dispatchers.io

            override val domainProvider: () -> String = {
                settingsModule.settings.domainShort
            }
        }
    )

    val networkModule = NetworkModule(
        dependencies = object : NetworkModuleDependencies {
            override val authFlowFactory: CodeAuthFlowFactory = authFlowFactory

            override val domainProvider: () -> String = {
                settingsModule.settings.domainNormalized
            }

            override val tokenProvider: () -> String = {
                settingsModule.settings.token
            }
        }
    )

    return RootComponentDefault(
        componentContext = componentContext,
        storeFactory = DefaultStoreFactory(),
        unauthorizedApi = networkModule.unauthorized,
        authorizedApi = networkModule.authorized,
        discoveryApi = networkModule.discovery,
        collectionsApi = networkModule.collections,
        oauthApi = networkModule.oauth,
        database = databaseModule.database,
        settings = settingsModule.settings,
        platformTools = platformTools,
        dispatchers = dispatchers,
        onSessionReady = onSessionReady,
        onSessionEnded = onSessionEnded,
        onPostConfirmed = onPostConfirmed,
    )
}
