package com.floatingfriends.app.ui

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.floatingfriends.app.FloatingFriendsApp
import com.floatingfriends.app.R
import com.floatingfriends.app.data.PowerMode
import com.floatingfriends.app.databinding.FragmentSettingsBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class SettingsFragment : Fragment() {

    private var _binding: FragmentSettingsBinding? = null
    private val binding get() = _binding!!
    private var suppressUpdates = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentSettingsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val repo = (requireActivity().application as FloatingFriendsApp).preferencesRepository

        binding.radioPowerMode.setOnCheckedChangeListener { _, checkedId ->
            if (suppressUpdates) return@setOnCheckedChangeListener
            val mode = when (checkedId) {
                R.id.rbBatterySaver -> PowerMode.BATTERY_SAVER
                R.id.rbPerformance -> PowerMode.PERFORMANCE
                else -> PowerMode.BALANCED
            }
            repo.updateGlobalSettings(powerMode = mode)
        }

        binding.btnOpenOverlaySettings.setOnClickListener {
            (requireActivity() as MainActivity).requestOverlayPermission()
        }

        binding.btnOpenNotificationSettings.setOnClickListener {
            val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, requireContext().packageName)
            }
            startActivity(intent)
        }

        binding.switchNotifActions.setOnCheckedChangeListener { _, isChecked ->
            if (!suppressUpdates) {
                repo.updateGlobalSettings(showNotificationActions = isChecked)
            }
        }

        binding.switchAutoStartBoot.setOnCheckedChangeListener { _, isChecked ->
            if (!suppressUpdates) {
                repo.updateGlobalSettings(autoStartOnBoot = isChecked)
            }
        }

        binding.btnRestoreDefaults.setOnClickListener {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.restore_confirm_title)
                .setMessage(R.string.restore_confirm_msg)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Restore") { _, _ ->
                    repo.restoreDefaults()
                    Toast.makeText(requireContext(), "Default settings restored.", Toast.LENGTH_SHORT).show()
                }
                .show()
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                repo.settings.collectLatest { settings ->
                    suppressUpdates = true
                    val rbId = when (settings.powerMode) {
                        PowerMode.BATTERY_SAVER -> R.id.rbBatterySaver
                        PowerMode.BALANCED -> R.id.rbBalanced
                        PowerMode.PERFORMANCE -> R.id.rbPerformance
                    }
                    binding.radioPowerMode.check(rbId)
                    binding.switchNotifActions.isChecked = settings.showNotificationActions
                    binding.switchAutoStartBoot.isChecked = settings.autoStartOnBoot
                    suppressUpdates = false
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val granted = Settings.canDrawOverlays(requireContext())
        binding.tvPermissionStatus.text = if (granted) {
            getString(R.string.permission_granted)
        } else {
            getString(R.string.permission_missing)
        }
        binding.tvPermissionStatus.setTextColor(
            ContextCompat.getColor(
                requireContext(),
                if (granted) R.color.ff_success else R.color.ff_warning
            )
        )
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
