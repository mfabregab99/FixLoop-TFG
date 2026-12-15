package com.marcal.fixloop;

import static android.content.ContentValues.TAG;

import android.Manifest;
import android.content.pm.PackageManager;
import android.location.Location;
import android.os.Bundle;
import android.os.Looper;
import android.util.Log;
import android.view.Menu;

import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationCallback;
import com.google.android.gms.location.LocationResult;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.google.android.gms.tasks.CancellationTokenSource;
import com.google.android.material.bottomnavigation.BottomNavigationView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.navigation.NavController;
import androidx.navigation.Navigation;
import androidx.navigation.ui.NavigationUI;

import com.marcal.fixloop.databinding.ActivityMainBinding;
import com.marcal.fixloop.network.RetrofitClient;
import com.marcal.fixloop.utils.SessionManager;

/**
 * Activitat principal que conté la navegació inferior (BottomNavigationView)
 * i el contenidor per als diferents Fragments (Home, Inbox, Profile, etc.)
 * Gestiona la visibilitat dels menús segons el rol de l'usuari
 */
public class MainActivity extends AppCompatActivity {

    private static final String TAG = "FIXLOOP_LOC";

    private ActivityMainBinding binding;
    private SessionManager sessionManager;
    private FusedLocationProviderClient fusedLocationClient;
    private LocationCallback locationCallback;

    // Permet cancel·lar la petició d'ubicació activa si l'activitat es tanca o destrueix
    private final CancellationTokenSource cancellationTokenSource = new CancellationTokenSource();

    // Llançador per demanar ACCESS_FINE_LOCATION i actuar quan l'usuari respongui
    private final ActivityResultLauncher<String> locationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> {
                if (isGranted) {
                    fetchAndSaveLocation();
                } else {
                    Log.w(TAG, "Permís ACCESS_FINE_LOCATION denegat");
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        sessionManager = new SessionManager(this);
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this);

        // Configuració de la navegació amb Android Jetpack Navigation
        BottomNavigationView navView = findViewById(R.id.nav_view);
        NavController navController = Navigation.findNavController(this, R.id.nav_host_fragment_activity_main);
        NavigationUI.setupWithNavController(binding.navView, navController);

        // --- Lògica de rols  ---

        // Recuperem el tipus d'usuari utilitzant el SessionManager
        String userType = sessionManager.getUserType();

        // Si és reparador, amaguem opcions que no són per a ell
        if ("reparador".equalsIgnoreCase(userType)) {
            Menu menu = navView.getMenu();

            menu.removeItem(R.id.navigation_favorits); // El reparador no guarda favorits
            menu.removeItem(R.id.navigation_crear);    // El reparador no crea sol·licituds
        }
    }

    @Override
    protected void onResume() {
        super.onResume();

        // Comprovem permisos i intentem obtenir i guardar la ubicació en entrar
        ensureLocationPermissionAndFetch();
    }

    //Si la app ja te el permis, busquem la ubicacio, sino demanem el permis de ubicacio
    private void ensureLocationPermissionAndFetch() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED) {
            fetchAndSaveLocation();
        } else {
            locationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION);
        }
    }

    // Primer provem getLastLocation(), si és null o falla, demanem una lectura nova
    private void fetchAndSaveLocation() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            return;
        }

        fusedLocationClient.getLastLocation()
                .addOnSuccessListener(this, location -> {
                    if (location != null) {
                        persistLocation(location);
                    } else {
                        requestFreshLocation();
                    }
                })
                .addOnFailureListener(e -> {
                    Log.e(TAG, "Error obtenint getLastLocation", e);
                    requestFreshLocation();
                });
    }

    // Demana una lectura activa d'una sola mostra i s'atura en rebre-la
    private void requestFreshLocation() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            return;
        }

        if (locationCallback != null) {
            fusedLocationClient.removeLocationUpdates(locationCallback);
        }

        LocationRequest request = new LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY)
                .setMinUpdateIntervalMillis(500L)
                .setMaxUpdates(1)
                .build();

        locationCallback = new LocationCallback() {
            @Override
            public void onLocationResult(@NonNull LocationResult locationResult) {
                Location loc = locationResult.getLastLocation();
                if (loc != null) {
                    persistLocation(loc);
                } else {
                    Log.w(TAG, "LocationResult sense ubicació");
                }
                fusedLocationClient.removeLocationUpdates(this);
            }
        };

        fusedLocationClient.requestLocationUpdates(request, locationCallback, Looper.getMainLooper());
    }

    // Guarda les coordenades a SessionManager i les sincronitza amb la BD si hi ha sessió activa
    private void persistLocation(Location location) {
        double lat = location.getLatitude();
        double lng = location.getLongitude();

        sessionManager.saveLocation(lat, lng);
        Log.d(TAG, "Ubicació guardada a sessió: " + lat + ", " + lng);

        if (sessionManager.isLoggedIn() && sessionManager.getUserId() > 0) {
            com.marcal.fixloop.model.LocationUpdateRequest req =
                    new com.marcal.fixloop.model.LocationUpdateRequest(sessionManager.getUserId(), lat, lng);

            RetrofitClient.getInstance().getMyApi().updateLocation(req)
                    .enqueue(new retrofit2.Callback<com.marcal.fixloop.model.AuthResponse>() {
                        @Override
                        public void onResponse(retrofit2.Call<com.marcal.fixloop.model.AuthResponse> call,
                                               retrofit2.Response<com.marcal.fixloop.model.AuthResponse> response) {
                            if (response.isSuccessful() && response.body() != null && response.body().isSuccess()) {
                                Log.d(TAG, "Ubicació sincronitzada a la BD");
                            } else {
                                Log.w(TAG, "No s'ha pogut sincronitzar la ubicació a la BD");
                            }
                        }

                        @Override
                        public void onFailure(retrofit2.Call<com.marcal.fixloop.model.AuthResponse> call, Throwable t) {
                            Log.e(TAG, "Error de xarxa sincronitzant ubicació", t);
                        }
                    });
        }
    }
    @Override
    protected void onStop() {
        super.onStop();
        if (locationCallback != null && fusedLocationClient != null) {
            fusedLocationClient.removeLocationUpdates(locationCallback);
        }
    }

    @Override
    protected void onDestroy() {
        // Evitem que quedi una consulta de localització pendent en destruir l'activitat
        cancellationTokenSource.cancel();
        super.onDestroy();
    }
}