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
import com.floatingfriends.app.character.CharacterType
import com.floatingfriends.app.character.MovementMode
import com.floatingfriends.app.data.CharacterConfig
import com.floatingfriends.app.databinding.FragmentCharacterSettingsBinding
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class CharacterSettingsFragment : Fragment() {

    private var _binding: FragmentCharacterSettingsBinding? = null
    private val binding get() = _binding!!

    private var selectedType = CharacterType.BUTTERFLY
    private var suppressListeners = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentCharacterSettingsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val repo = (requireActivity().application as FloatingFriendsApp).preferencesRepository

        fun currentConfig(): CharacterConfig = repo.settings.value.configFor(selectedType)

        binding.toggleCharacterSelect.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            selectedType = if (checkedId == R.id.btnSelectBird) {
                CharacterType.BIRD
            } else {
                CharacterType.BUTTERFLY
            }
            bindConfig(currentConfig())
        }

        binding.switchCharEnabled.setOnCheckedChangeListener { _, isChecked ->
            if (suppressListeners) return@setOnCheckedChangeListener
            repo.updateCharacterConfig(currentConfig().copy(enabled = isChecked))
        }

        binding.btnCountMinus.setOnClickListener {
            val c = currentConfig()
            if (c.instanceCount > 1) {
                repo.updateCharacterConfig(c.copy(instanceCount = c.instanceCount - 1))
            }
        }

        binding.btnCountPlus.setOnClickListener {
            val c = currentConfig()
            if (c.instanceCount < 5) {
                repo.updateCharacterConfig(c.copy(instanceCount = c.instanceCount + 1))
            }
        }

        binding.sliderSize.addOnChangeListener { _, value, fromUser ->
            binding.tvSizeLabel.text = "Size: ${(value * 100f).roundToInt()}%"
            if (fromUser && !suppressListeners) {
                repo.updateCharacterConfig(currentConfig().copy(sizeScale = value))
            }
        }

        binding.sliderMoveSpeed.addOnChangeListener { _, value, fromUser ->
            binding.tvMoveSpeedLabel.text = String.format("Movement Speed: %.1fx", value)
            if (fromUser && !suppressListeners) {
                repo.updateCharacterConfig(currentConfig().copy(moveSpeed = value))
            }
        }

        binding.sliderAnimSpeed.addOnChangeListener { _, value, fromUser ->
            binding.tvAnimSpeedLabel.text = String.format("Animation Speed: %.1fx", value)
            if (fromUser && !suppressListeners) {
                repo.updateCharacterConfig(currentConfig().copy(animSpeed = value))
            }
        }

        binding.sliderOpacity.addOnChangeListener { _, value, fromUser ->
            binding.tvOpacityLabel.text = "Opacity: ${(value * 100f).roundToInt()}%"
            if (fromUser && !suppressListeners) {
                repo.updateCharacterConfig(currentConfig().copy(opacity = value))
            }
        }

        binding.chipGroupMovementMode.setOnCheckedStateChangeListener { _, checkedIds ->
            if (suppressListeners || checkedIds.isEmpty()) return@setOnCheckedStateChangeListener
            val mode = when (checkedIds.first()) {
                R.id.chipModePlayful -> MovementMode.PLAYFUL
                R.id.chipModeCalm -> MovementMode.CALM
                R.id.chipModeEdgePerch -> MovementMode.EDGE_PERCH
                else -> MovementMode.NATURAL
            }
            repo.updateCharacterConfig(currentConfig().copy(movementMode = mode))
        }

        binding.switchSingleTap.setOnCheckedChangeListener { _, isChecked ->
            if (!suppressListeners) {
                repo.updateCharacterConfig(currentConfig().copy(tapReactionEnabled = isChecked))
            }
        }
        binding.switchDoubleTap.setOnCheckedChangeListener { _, isChecked ->
            if (!suppressListeners) {
                repo.updateCharacterConfig(currentConfig().copy(doubleTapReactionEnabled = isChecked))
            }
        }
        binding.switchLongPress.setOnCheckedChangeListener { _, isChecked ->
            if (!suppressListeners) {
                repo.updateCharacterConfig(currentConfig().copy(longPressMenuEnabled = isChecked))
            }
        }
        binding.switchDrag.setOnCheckedChangeListener { _, isChecked ->
            if (!suppressListeners) {
                repo.updateCharacterConfig(currentConfig().copy(dragEnabled = isChecked))
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                repo.settings.collectLatest { settings ->
                    bindConfig(settings.configFor(selectedType))
                }
            }
        }
    }

    private fun bindConfig(c: CharacterConfig) {
        suppressListeners = true
        binding.switchCharEnabled.isChecked = c.enabled
        binding.tvInstanceCount.text = c.instanceCount.toString()

        binding.sliderSize.value = c.sizeScale.coerceIn(0.5f, 1.8f)
        binding.tvSizeLabel.text = "Size: ${(c.sizeScale * 100f).roundToInt()}%"

        binding.sliderMoveSpeed.value = c.moveSpeed.coerceIn(0.4f, 2.0f)
        binding.tvMoveSpeedLabel.text = String.format("Movement Speed: %.1fx", c.moveSpeed)

        binding.sliderAnimSpeed.value = c.animSpeed.coerceIn(0.5f, 2.0f)
        binding.tvAnimSpeedLabel.text = String.format("Animation Speed: %.1fx", c.animSpeed)

        binding.sliderOpacity.value = c.opacity.coerceIn(0.25f, 1.0f)
        binding.tvOpacityLabel.text = "Opacity: ${(c.opacity * 100f).roundToInt()}%"

        val chipId = when (c.movementMode) {
            MovementMode.NATURAL -> R.id.chipModeNatural
            MovementMode.PLAYFUL -> R.id.chipModePlayful
            MovementMode.CALM -> R.id.chipModeCalm
            MovementMode.EDGE_PERCH -> R.id.chipModeEdgePerch
        }
        binding.chipGroupMovementMode.check(chipId)

        binding.switchSingleTap.isChecked = c.tapReactionEnabled
        binding.switchDoubleTap.isChecked = c.doubleTapReactionEnabled
        binding.switchLongPress.isChecked = c.longPressMenuEnabled
        binding.switchDrag.isChecked = c.dragEnabled
        suppressListeners = false
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
