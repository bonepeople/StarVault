package com.bonepeople.android.starvault.global.base

import android.os.Bundle
import android.view.View
import com.bonepeople.android.starvault.global.VaultManager
import com.bonepeople.android.starvault.module.start.StartActivity

abstract class VaultSessionFragment : BaseFragment() {
    private var redirectingToUnlock = false

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        if (!ensureSession()) return
        super.onViewCreated(view, savedInstanceState)
    }

    override fun onResume() {
        super.onResume()
        ensureSession()
    }

    private fun ensureSession(): Boolean {
        if (VaultManager.currentSession != null) return true
        if (!redirectingToUnlock) {
            redirectingToUnlock = true
            startActivity(StartActivity.newSessionRequiredIntent(requireContext()))
        }
        return false
    }
}