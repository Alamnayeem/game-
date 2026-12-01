package com.floatingfriends.app.ui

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
import com.floatingfriends.app.data.OverlayRunState
import com.floatingfriends.app.data.PreferencesRepository
import com.floatingfriends.app.databinding.FragmentHomeBinding
import com.floatingfriends.app.service.OverlayService
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class HomeFragment : Fragment() {

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!
    private var suppressToggleCallbacks = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHomeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val repo = (requireActivity().application as FloatingFriendsApp).preferencesRepository

        binding.btnGrantPermission.setOnClickListener {
            (requireActivity() as MainActivity).requestOverlayPermission()
        }

        binding.switchHomeButterfly.setOnCheckedChangeListener { _, isChecked ->
            if (suppressToggleCallbacks) return@setOnCheckedChangeListener
            val current = repo.settings.value.butterfly
            repo.updateCharacterConfig(current.copy(enabled = isChecked))
        }

        binding.switchHomeBird.setOnCheckedChangeListener { _, isChecked ->
            if (suppressToggleCallbacks) return@setOnCheckedChangeListener
            val current = repo.settings.value.bird
            repo.updateCharacterConfig(current.copy(enabled = isChecked))
        }

        binding.cardSelectButterfly.setOnClickListener {
            binding.switchHomeButterfly.isChecked = !binding.switchHomeButterfly.isChecked
        }

        binding.cardSelectBird.setOnClickListener {
            binding.switchHomeBird.isChecked = !binding.switchHomeBird.isChecked
        }

        binding.btnStartFloating.setOnClickListener {
            val s = repo.settings.value
            if (!s.butterfly.enabled && !s.bird.enabled) {
                Toast.makeText(
                    requireContext(),
                    "Select Butterfly, Bird, or both before starting.",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }
            (requireActivity() as MainActivity).startFloatingWithChecks()
        }

        binding.btnStopFloating.setOnClickListener {
            OverlayService.stopOverlay(requireContext())
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    repo.settings.collectLatest { settings ->
                        suppressToggleCallbacks = true
                        binding.switchHomeButterfly.isChecked = settings.butterfly.enabled
                        binding.switchHomeBird.isChecked = settings.bird.enabled
                        suppressToggleCallbacks = false

                        val primary = ContextCompat.getColor(requireContext(), R.color.ff_primary)
                        val outline = ContextCompat.getColor(requireContext(), R.color.ff_outline)
                        binding.cardSelectButterfly.strokeColor =
                            if (settings.butterfly.enabled) primary else outline
                        binding.cardSelectBird.strokeColor =
                            if (settings.bird.enabled) primary else outline

                        binding.characterPreviewView.setSettings(settings)
                    }
                }
                launch {
                    PreferencesRepository.overlayStatus.collectLatest { status ->
                        val suffix = if (status.hidden) getString(R.string.status_hidden_suffix) else ""
                        when (status.runState) {
                            OverlayRunState.RUNNING -> {
                                binding.tvRunningStatus.text = getString(R.string.status_running) + suffix
                                binding.tvRunningStatus.setTextColor(
                                    ContextCompat.getColor(requireContext(), R.color.ff_success)
                                )
                                binding.btnStartFloating.isEnabled = false
                                binding.btnStopFloating.isEnabled = true
                            }
                            OverlayRunState.PAUSED -> {
                                binding.tvRunningStatus.text = getString(R.string.status_paused) + suffix
                                binding.tvRunningStatus.setTextColor(
                                    ContextCompat.getColor(requireContext(), R.color.ff_warning)
                                )
                                binding.btnStartFloating.isEnabled = false
                                binding.btnStopFloating.isEnabled = true
                            }
                            OverlayRunState.STOPPED -> {
                                binding.tvRunningStatus.text = getString(R.string.status_stopped)
                                binding.tvRunningStatus.setTextColor(
                                    ContextCompat.getColor(requireContext(), R.color.ff_text_secondary)
                                )
                                binding.btnStartFloating.isEnabled = true
                                binding.btnStopFloating.isEnabled = false
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val hasPermission = Settings.canDrawOverlays(requireContext())
        binding.cardPermissionBanner.visibility = if (hasPermission) View.GONE else View.VISIBLE
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
