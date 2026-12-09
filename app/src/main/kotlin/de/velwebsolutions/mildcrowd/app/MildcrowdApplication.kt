package de.velwebsolutions.mildcrowd.app

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import dagger.hilt.android.HiltAndroidApp
import de.velwebsolutions.mildcrowd.app.shell.AppHost
import de.velwebsolutions.mildcrowd.core.diagnostics.ClientErrors
import de.velwebsolutions.mildcrowd.core.network.ApiClient
import javax.inject.Inject

/** The app: Hilt's graph, the image loader of [AppHost] and the error reports of the test builds. */
@HiltAndroidApp
class MildcrowdApplication : Application(), SingletonImageLoader.Factory {
    @Inject lateinit var apiClient: ApiClient

    override fun onCreate() {
        super.onCreate()
        // Test builds (staging, Google Play testing) report crashes and unexpected errors to the staging server.
        ClientErrors.start(this, BuildConfig.CLIENT_ERRORS, apiClient, "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader = AppHost.imageLoader(context, apiClient)
}
