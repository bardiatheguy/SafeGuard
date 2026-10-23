package com.bardject.safeguard.ui.settings.data

import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.bardject.safeguard.Constants
import com.bardject.safeguard.R
import com.bardject.safeguard.databinding.FragmentSettingsDataBinding
import com.bardject.safeguard.ui.common.setOnRippleClickListener
import com.bardject.safeguard.ui.common.showToast
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch

class SettingsDataFragment : Fragment() {
    private var _binding: FragmentSettingsDataBinding? = null
    private val binding get() = _binding!!
    private val viewModel: SettingsDataViewModel by viewModels()

    private val exportLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument(
            Constants.System.MIME_TYPE_JSON)) { uri: Uri? ->
        uri?.let { viewModel.exportBackup(it) }
    }

    private val importLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let { viewModel.importBackup(it) }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentSettingsDataBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupListeners()
        observeViewModel()
    }

    private fun setupListeners() {
        binding.ivBack.setOnRippleClickListener {
            findNavController().popBackStack()
        }

        binding.btnExportBackup.setOnClickListener {
            exportLauncher.launch(Constants.System.BACKUP_JSON_FILE_NAME)
        }

        binding.btnImportBackup.setOnClickListener {
            if (viewModel.isListLockActive()) {
                showToast(getString(R.string.toast_restore_blocked))
                return@setOnClickListener
            }
            MaterialAlertDialogBuilder(requireContext())
                .setTitle(getString(R.string.dialog_title_restore))
                .setMessage(getString(R.string.dialog_msg_restore))
                .setPositiveButton(getString(R.string.btn_import_backup)) { _, _ ->
                    importLauncher.launch("*/*")
                }
                .setNegativeButton(getString(R.string.cancel), null)
                .show()
        }
    }

    private fun observeViewModel() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiEvent.collect { message ->
                    showToast(message)
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}