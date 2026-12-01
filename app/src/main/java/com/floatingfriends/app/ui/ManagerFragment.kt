package com.floatingfriends.app.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.floatingfriends.app.FloatingFriendsApp
import com.floatingfriends.app.R
import com.floatingfriends.app.data.OverlayRunState
import com.floatingfriends.app.data.PreferencesRepository
import com.floatingfriends.app.databinding.FragmentManagerBinding
import com.floatingfriends.app.service.OverlayService
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class ManagerFragment : Fragment() {

    private var _binding: FragmentManagerBinding? = null
    private val binding get() = _binding!!
    private var suppressSwitches = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentManagerBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val repo = (requireActivity().application as FloatingFriendsApp).preferencesRepository

        binding.switchManagerButterfly.setOnCheckedChangeListener { _, isChecked ->
            if (!suppressSwitches) {
                repo.updateCharacterConfig(repo.settings.value.butterfly.copy(enabled = isChecked))
            }
        }

        binding.switchManagerBird.setOnCheckedChangeListener { _, isChecked ->
            if (!suppressSwitches) {
                repo.updateCharacterConfig(repo.settings.value.bird.copy(enabled = isChecked))
            }
        }

        binding.switchQuickControl.setOnCheckedChangeListener { _, isChecked ->
            if (!suppressSwitches) {
                repo.updateGlobalSettings(quickControlEnabled = isChecked)
            }
        }

        binding.btnPauseResume.setOnClickListener {
            OverlayService.sendAction(requireContext(), OverlayService.ACTION_TOGGLE_PAUSE)
        }

        binding.btnHideShow.setOnClickListener {
            OverlayService.sendAction(requireContext(), OverlayService.ACTION_TOGGLE_HIDE)
        }

        binding.btnStopAll.setOnClickListener {
            OverlayService.stopOverlay(requireContext())
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    repo.settings.collectLatest { settings ->
                        suppressSwitches = true
                        binding.switchManagerButterfly.isChecked = settings.butterfly.enabled
                        binding.switchManagerBird.isChecked = settings.bird.enabled
                        binding.switchQuickControl.isChecked = settings.quickControlEnabled
                        suppressSwitches = false
                    }
                }
                launch {
                    PreferencesRepository.overlayStatus.collectLatest { status ->
                        val active = status.runState != OverlayRunState.STOPPED
                        binding.btnPauseResume.isEnabled = active
                        binding.btnHideShow.isEnabled = active
                        binding.btnStopAll.isEnabled = active

                        binding.btnPauseResume.text =
                            if (status.runState == OverlayRunState.PAUSED) getString(R.string.action_resume)
                            else getString(R.string.action_pause)

                        binding.btnHideShow.text =
                            if (status.hidden) "Show Characters" else "Hide Characters"

                        binding.tvManagerStatus.text = when (status.runState) {
                            OverlayRunState.STOPPED -> "Overlay service is stopped"
                            OverlayRunState.PAUSED ->
                                "Paused · ${status.activeButterflyCount} Butterfly, ${status.activeBirdCount} Bird"
                            OverlayRunState.RUNNING ->
                                if (status.hidden) "Hidden · Overlay active"
                                else "Active · ${status.activeButterflyCount} Butterfly, ${status.activeBirdCount} Bird"
                        }
                    }
                }
            }
        }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
