package me.shedaniel.discordrpc.touring

import android.Manifest
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.gms.maps.GoogleMap.CameraPerspective
import com.google.android.libraries.navigation.NavigationApi
import com.google.android.libraries.navigation.NavigationFragment
import com.google.android.libraries.navigation.Navigator
import com.google.android.libraries.navigation.RoadSnappedLocationProvider
import com.google.android.libraries.navigation.RoutingOptions
import com.google.android.libraries.navigation.TermsAndConditionsCheckOption
import com.google.android.libraries.navigation.Waypoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.shedaniel.discordrpc.R
import me.shedaniel.discordrpc.graph
import me.shedaniel.discordrpc.sources.TouringProgressSnapshot
import me.shedaniel.discordrpc.service.PresenceService
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class TouringActivity : FragmentActivity() {
    private lateinit var destinationInput: EditText
    private lateinit var progressText: TextView
    private lateinit var navigationFragment: NavigationFragment

    private var navigator: Navigator? = null
    private var locationProvider: RoadSnappedLocationProvider? = null
    private val tracker = TouringProgressTracker()
    private var trackerStarted = false
    private var touringSourceStarted = false
    private var listenersRegistered = false
    private var pendingDestination: String? = null
    private var currentDestination = ""
    private var currentLocation = "Locating…"
    private var lastGeocodeAtMs = 0L
    private var lastGeocodeLocation: Location? = null

    private val permissionRequest = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        if (result[Manifest.permission.ACCESS_FINE_LOCATION] == true) {
            initializeNavigation()
        } else {
            progressText.text = "Precise location permission is required for motorcycle navigation."
        }
    }

    private val remainingListener = Navigator.RemainingTimeOrDistanceChangedListener {
        refreshProgress()
    }

    private val routeListener = Navigator.RouteChangedListener {
        refreshProgress()
    }

    private val arrivalListener = Navigator.ArrivalListener { event ->
        if (event.isFinalDestination) {
            val completed = tracker.complete()
            val estimate = navigator?.currentTimeAndDistance
            graph.touringSource.update(
                completed.toSnapshot(),
                estimate?.seconds ?: 0,
                currentLocation,
            )
            stopLocationUpdates()
            navigator?.stopGuidance()
            navigator?.clearDestinations()
            progressText.text = "Arrived at $currentDestination."
        }
    }

    private val locationListener = object : RoadSnappedLocationProvider.LocationListener {
        override fun onLocationChanged(location: Location) {
            resolveLocation(location)
        }

        override fun onRawLocationUpdate(location: Location) {
            resolveLocation(location)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_touring)

        destinationInput = findViewById(R.id.touring_destination)
        progressText = findViewById(R.id.touring_progress)
        navigationFragment = supportFragmentManager.findFragmentById(R.id.navigation_fragment) as NavigationFragment

        findViewById<Button>(R.id.touring_start).setOnClickListener { startNavigation() }
        findViewById<Button>(R.id.touring_stop).setOnClickListener { stopTouring() }
    }

    private fun hasFineLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun startNavigation() {
        val destination = destinationInput.text.toString().trim()
        if (destination.isBlank()) {
            destinationInput.error = "Enter a destination"
            return
        }
        pendingDestination = destination

        if (!hasFineLocationPermission()) {
            permissionRequest.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                ),
            )
            return
        }
        if (navigator == null) {
            initializeNavigation()
            return
        }
        resolveDestination(destination)
    }

    private fun initializeNavigation() {
        if (navigator != null || !hasFineLocationPermission()) return
        progressText.text = "Initializing Google Navigation…"
        NavigationApi.getNavigator(
            this,
            object : NavigationApi.NavigatorListener {
                override fun onNavigatorReady(readyNavigator: Navigator) {
                    navigator = readyNavigator
                    navigationFragment.getMapAsync { map ->
                        map.followMyLocation(CameraPerspective.TILTED)
                    }
                    pendingDestination?.let(::resolveDestination)
                        ?: run { progressText.text = "Enter a destination and start your ride." }
                }

                override fun onError(errorCode: Int) {
                    progressText.text = "Google Navigation error ($errorCode). Check the API key, billing, location permission and Navigation terms."
                }
            },
            TermsAndConditionsCheckOption.ENABLED,
        )
    }

    private fun resolveDestination(destination: String) {
        progressText.text = "Finding $destination…"
        lifecycleScope.launch {
            @Suppress("DEPRECATION")
            val address = withContext(Dispatchers.IO) {
                runCatching {
                    Geocoder(this@TouringActivity, Locale.getDefault())
                        .getFromLocationName(destination, 1)
                        ?.firstOrNull()
                }.getOrNull()
            }

            if (address == null) {
                progressText.text = "Destination not found. Try a more specific place name."
                return@launch
            }

            val waypoint = Waypoint.builder()
                .setLatLng(address.latitude, address.longitude)
                .setTitle(destination)
                .build()
            val routingOptions = RoutingOptions().apply {
                travelMode(RoutingOptions.TravelMode.TWO_WHEELER)
            }

            progressText.text = "Calculating motorcycle route…"
            val readyNavigator = navigator
            if (readyNavigator == null) {
                progressText.text = "Navigation is not ready. Try again."
                return@launch
            }

            readyNavigator.setDestination(waypoint, routingOptions) { routeDescription ->
                val status = routeDescription.routeStatus
                if (status == Navigator.RouteStatus.OK) {
                    currentDestination = destination
                    pendingDestination = null
                    trackerStarted = false
                    touringSourceStarted = false
                    registerNavigationListeners()
                    startLocationUpdates()
                    readyNavigator.startGuidance()
                    refreshProgress()
                    if (graph.tokens.token.value.isNullOrBlank()) {
                        progressText.text = "Navigation started. Sign in from the home screen to publish your Discord presence."
                    } else {
                        graph.settingsStore.update { it.copy(enabled = true) }
                        if (PresenceService.start(this@TouringActivity)) {
                            progressText.text = "Navigating to $destination. Discord presence sharing is enabled."
                        } else {
                            progressText.text = "Navigation started, but Discord's background service could not start."
                        }
                    }
                } else {
                    progressText.text = "Could not calculate the route: $status"
                }
            }
        }
    }

    private fun registerNavigationListeners() {
        val currentNavigator = navigator ?: return
        if (listenersRegistered) return
        currentNavigator.addRemainingTimeOrDistanceChangedListener(30, 100, remainingListener)
        currentNavigator.addRouteChangedListener(routeListener)
        currentNavigator.addArrivalListener(arrivalListener)
        listenersRegistered = true
    }

    private fun refreshProgress() {
        val estimate = navigator?.currentTimeAndDistance ?: return
        val snapshot = if (!trackerStarted) {
            trackerStarted = true
            tracker.begin(estimate.meters)
        } else {
            tracker.update(estimate.meters)
        }

        val snapshotForSource = snapshot.toSnapshot()
        if (!touringSourceStarted) {
            graph.touringSource.begin(currentDestination, snapshotForSource, estimate.seconds, currentLocation)
            touringSourceStarted = true
        } else {
            graph.touringSource.update(snapshotForSource, estimate.seconds, currentLocation)
        }

        val eta = SimpleDateFormat("HH:mm", Locale.getDefault())
            .format(Date(System.currentTimeMillis() + estimate.seconds.coerceAtLeast(0) * 1000L))
        progressText.text = String.format(
            Locale.getDefault(),
            "%.1f km reached / %.1f km total · %.1f km left · %d%% · ETA %s",
            snapshot.reachedMeters / 1000.0,
            snapshot.totalMeters / 1000.0,
            snapshot.remainingMeters / 1000.0,
            snapshot.percent,
            eta,
        )
    }

    private fun startLocationUpdates() {
        if (locationProvider != null) return
        locationProvider = NavigationApi.getRoadSnappedLocationProvider(application)?.also {
            it.addLocationListener(locationListener)
        }
    }

    private fun stopLocationUpdates() {
        locationProvider?.removeLocationListener(locationListener)
        locationProvider = null
    }

    private fun resolveLocation(location: Location) {
        if (!touringSourceStarted) return
        val now = System.currentTimeMillis()
        val previous = lastGeocodeLocation
        if (now - lastGeocodeAtMs < 60_000L) return
        if (previous != null && previous.distanceTo(location) < 500f) return

        lastGeocodeAtMs = now
        lastGeocodeLocation = Location(location)
        lifecycleScope.launch {
            @Suppress("DEPRECATION")
            val label = withContext(Dispatchers.IO) {
                runCatching {
                    val address = Geocoder(this@TouringActivity, Locale.getDefault())
                        .getFromLocation(location.latitude, location.longitude, 1)
                        ?.firstOrNull()
                    address?.let {
                        listOfNotNull(it.thoroughfare, it.subThoroughfare, it.subLocality, it.locality, it.subAdminArea)
                            .distinct()
                            .joinToString(", ")
                            .ifBlank { it.getAddressLine(0) }
                    }
                }.getOrNull()
            }
            if (!label.isNullOrBlank()) {
                currentLocation = label
                refreshProgress()
            }
        }
    }

    private fun stopTouring() {
        navigator?.stopGuidance()
        navigator?.clearDestinations()
        unregisterNavigationListeners()
        stopLocationUpdates()
        graph.touringSource.finish()
        trackerStarted = false
        touringSourceStarted = false
        currentDestination = ""
        pendingDestination = null
        progressText.text = "Touring stopped."
    }

    private fun unregisterNavigationListeners() {
        val currentNavigator = navigator ?: return
        if (!listenersRegistered) return
        currentNavigator.removeRemainingTimeOrDistanceChangedListener(remainingListener)
        currentNavigator.removeRouteChangedListener(routeListener)
        currentNavigator.removeArrivalListener(arrivalListener)
        listenersRegistered = false
    }

    override fun onDestroy() {
        if (isFinishing) {
            stopTouring()
            navigator?.cleanup()
            navigator = null
        }
        super.onDestroy()
    }
}

private fun TouringProgress.toSnapshot() = TouringProgressSnapshot(
    reachedMeters = reachedMeters,
    remainingMeters = remainingMeters,
    totalMeters = totalMeters,
)
