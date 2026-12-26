package com.bardject.safeguard.ui.websites

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.os.BundleCompat
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bardject.safeguard.Constants
import com.bardject.safeguard.R
import com.bardject.safeguard.databinding.DialogShareListBinding
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import kotlinx.coroutines.launch

class ShareListSheet : BottomSheetDialogFragment() {
    private var _binding: DialogShareListBinding? = null
    private val binding get() = _binding!!
    private val viewModel: WebsitesViewModel by viewModels({ requireParentFragment() })
    private val fileUri get() = BundleCompat.getParcelable(requireArguments(), ARG_URI, Uri::class.java)!!
    private val saveLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument(Constants.System.MIME_TYPE_TEXT)) { uri: Uri? ->
        uri?.let { viewModel.exportSitesToUri(it) }
        dismiss()
    }

    companion object {
        private const val TAG = "ShareListSheet"
        private const val ARG_URI = "file_uri"

        fun show(fragmentManager: FragmentManager, uri: Uri) {
            ShareListSheet().apply {
                arguments = Bundle().apply {
                    putParcelable(ARG_URI, uri)
                }
            }.show(fragmentManager, TAG)
        }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = DialogShareListBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val appsAdapter = ShareAppAdapter { app -> shareTo(app) }
        binding.rvShareApps.layoutManager = GridLayoutManager(requireContext(), 2, RecyclerView.HORIZONTAL, false)
        binding.rvShareApps.adapter = appsAdapter

        binding.btnShareVia.setOnClickListener {
            startActivity(Intent.createChooser(buildSendIntent(), getString(R.string.desc_export_list)))
            dismiss()
        }
        binding.btnDownload.setOnClickListener { saveLauncher.launch(Constants.System.BACKUP_FILE_NAME) }

        viewModel.loadShareApps()
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.shareApps.collect { apps -> appsAdapter.submitList(apps) }
            }
        }
    }

    override fun getTheme() = R.style.ThemeOverlay_PersonalSiteBlocker_ShareSheet

    override fun onStart() {
        super.onStart()
        (dialog as? BottomSheetDialog)?.behavior?.state = BottomSheetBehavior.STATE_EXPANDED
    }

    private fun shareTo(app: ShareApp) {
        startActivity(buildSendIntent().setClassName(app.packageName, app.activityName))
        dismiss()
    }

    private fun buildSendIntent() = Intent(Intent.ACTION_SEND).apply {
        type = Constants.System.MIME_TYPE_TEXT
        putExtra(Intent.EXTRA_STREAM, fileUri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}