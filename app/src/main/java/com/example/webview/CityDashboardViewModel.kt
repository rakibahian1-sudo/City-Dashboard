package com.example.webview

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import androidx.lifecycle.AndroidViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class DashboardUiState(
  val isLoading: Boolean = true,
  val progress: Int = 0,
  val isRefreshing: Boolean = false,
  val isOffline: Boolean = false,
  val canGoBack: Boolean = false,
  val hasLoadedOnce: Boolean = false,
)

class CityDashboardViewModel(application: Application) : AndroidViewModel(application) {
  private val _uiState =
    MutableStateFlow(
      DashboardUiState(
        isLoading = NetworkUtils.isNetworkAvailable(application),
        isOffline = !NetworkUtils.isNetworkAvailable(application),
      )
    )
  val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()

  private val connectivityManager =
    application.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

  private var isNetworkAvailable = NetworkUtils.isNetworkAvailable(application)
  private var currentPageFailed = false

  private val networkCallback =
    object : ConnectivityManager.NetworkCallback() {
      override fun onAvailable(network: Network) {
        isNetworkAvailable = true
      }

      override fun onLost(network: Network) {
        isNetworkAvailable = NetworkUtils.isNetworkAvailable(getApplication())
      }

      override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
        isNetworkAvailable =
          capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
      }
    }

  init {
    val request =
      NetworkRequest.Builder()
        .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        .build()
    try {
      connectivityManager?.registerNetworkCallback(request, networkCallback)
    } catch (_: Exception) {
      // Fallback to point-in-time checks via NetworkUtils
    }
  }

  override fun onCleared() {
    super.onCleared()
    try {
      connectivityManager?.unregisterNetworkCallback(networkCallback)
    } catch (_: Exception) {}
  }

  fun onPageStarted() {
    currentPageFailed = false
    _uiState.update { state ->
      state.copy(isLoading = true, progress = 10)
    }
  }

  fun onProgressChanged(newProgress: Int, canGoBack: Boolean) {
    _uiState.update { state ->
      state.copy(
        progress = newProgress,
        isLoading = newProgress < 100 && !currentPageFailed,
        canGoBack = canGoBack,
      )
    }
  }

  fun onPageFinished(canGoBack: Boolean) {
    val succeeded = !currentPageFailed
    _uiState.update { state ->
      state.copy(
        isLoading = false,
        isRefreshing = false,
        progress = 100,
        canGoBack = canGoBack,
        isOffline = if (succeeded) false else state.isOffline,
        hasLoadedOnce = if (succeeded) true else state.hasLoadedOnce,
      )
    }
  }

  fun onMainFrameError(isLikelyOfflineError: Boolean) {
    val onlineNow = NetworkUtils.isNetworkAvailable(getApplication())
    if (!onlineNow || isLikelyOfflineError) {
      currentPageFailed = true
      _uiState.update { state ->
        state.copy(
          isLoading = false,
          isRefreshing = false,
          isOffline = true,
        )
      }
    }
  }

  fun onPullToRefresh(): Boolean {
    val onlineNow = NetworkUtils.isNetworkAvailable(getApplication())
    if (!onlineNow) {
      _uiState.update { it.copy(isRefreshing = false, isLoading = false, isOffline = true) }
      return false
    }
    currentPageFailed = false
    _uiState.update { it.copy(isRefreshing = true, isLoading = true, isOffline = false) }
    return true
  }

  fun onRetryClicked(): Boolean {
    val onlineNow = NetworkUtils.isNetworkAvailable(getApplication())
    if (!onlineNow) {
      _uiState.update { it.copy(isOffline = true, isLoading = false, isRefreshing = false) }
      return false
    }
    currentPageFailed = false
    _uiState.update { it.copy(isOffline = false, isLoading = true, progress = 10) }
    return true
  }

  fun updateCanGoBack(canGoBack: Boolean) {
    _uiState.update { it.copy(canGoBack = canGoBack) }
  }
}
