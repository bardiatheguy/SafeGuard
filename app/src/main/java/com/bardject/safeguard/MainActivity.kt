package com.bardject.safeguard

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.edit
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.ui.setupWithNavController
import com.bardject.safeguard.databinding.ActivityMainBinding
import com.bardject.safeguard.ui.common.appLockPrefs
import com.bardject.safeguard.ui.common.blockerPrefs
import com.bardject.safeguard.ui.onboarding.OnboardingActivity
import com.bardject.safeguard.ui.settings.ThemeMode

class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = blockerPrefs()
        val savedOrdinal = prefs.getInt(Constants.Keys.THEME_MODE, ThemeMode.SYSTEM_DEFAULT.ordinal)
        AppCompatDelegate.setDefaultNightMode(ThemeMode.fromOrdinalSafe(savedOrdinal).nightMode)

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val navHostFragment = supportFragmentManager
            .findFragmentById(R.id.nav_host_fragment) as NavHostFragment

        val navController = navHostFragment.navController


        binding.bottomNavigation.setupWithNavController(navController)

        if (!appLockPrefs().getBoolean(Constants.Keys.ONBOARDING_DONE, false)) {
            appLockPrefs().edit { putBoolean(Constants.Keys.ONBOARDING_DONE, true) }
            if (isNewInstall())
                startActivity(Intent(this, OnboardingActivity::class.java))
        }
    }

    @Suppress("DEPRECATION")
    private fun isNewInstall(): Boolean {
        val info = packageManager.getPackageInfo(packageName, 0)
        return info.firstInstallTime == info.lastUpdateTime
    }
}