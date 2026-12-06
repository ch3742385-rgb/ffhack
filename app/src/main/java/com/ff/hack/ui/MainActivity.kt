package com.ff.hack.ui

import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import com.ff.hack.R
import com.ff.hack.service.AimAccessibility
import com.ff.hack.service.HackService

class MainActivity : AppCompatActivity() {

    private val REQ_OVERLAY    = 1001
    private val REQ_PROJECTION = 1002

    private lateinit var btnStart: Button
    private lateinit var tvStatus: TextView
    private lateinit var tvPerms: TextView
    private lateinit var swEsp: Switch
    private lateinit var swAimbot: Switch
    private lateinit var sbSens: SeekBar

    private var running = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        btnStart  = findViewById(R.id.btn_start)
        tvStatus  = findViewById(R.id.tv_status)
        tvPerms   = findViewById(R.id.tv_perms)
        swEsp     = findViewById(R.id.sw_esp)
        swAimbot  = findViewById(R.id.sw_aimbot)
        sbSens    = findViewById(R.id.sb_sens)

        sbSens.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, f: Boolean) {
                HackService.sensitivity = p
                AimAccessibility.sensitivity = p
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        swEsp.setOnCheckedChangeListener { _, c -> HackService.espEnabled = c }
        swAimbot.setOnCheckedChangeListener { _, c ->
            HackService.aimbotEnabled = c
            AimAccessibility.aimbotEnabled = c
        }

        btnStart.setOnClickListener {
            if (!running) requestPermissionsAndStart()
            else stopHack()
        }

        checkPermissionStatus()
    }

    private fun requestPermissionsAndStart() {
        // 1. permissão de overlay
        if (!Settings.canDrawOverlays(this)) {
            tvPerms.text = "Conceda permissão de sobreposição…"
            startActivityForResult(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")),
                REQ_OVERLAY
            )
            return
        }

        // 2. accessibility service
        if (AimAccessibility.instance == null) {
            tvPerms.text = "Ative o serviço de acessibilidade → Configurações > Acessibilidade > Serviços do Sistema"
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            return
        }

        // 3. MediaProjection
        val mpm = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        startActivityForResult(mpm.createScreenCaptureIntent(), REQ_PROJECTION)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)

        when (requestCode) {
            REQ_OVERLAY -> requestPermissionsAndStart()
            REQ_PROJECTION -> {
                if (resultCode == Activity.RESULT_OK && data != null) {
                    HackService.start(this, resultCode, data)
                    running = true
                    btnStart.text = "PARAR"
                    tvStatus.text = "ativo — detectando inimigos"
                    tvPerms.text  = ""
                } else {
                    tvPerms.text = "Permissão de captura negada"
                }
            }
        }
    }

    private fun stopHack() {
        HackService.stop(this)
        running = false
        btnStart.text = "INICIAR"
        tvStatus.text = "inativo"
    }

    private fun checkPermissionStatus() {
        val msgs = mutableListOf<String>()
        if (!Settings.canDrawOverlays(this)) msgs.add("⚠ sobreposição não concedida")
        if (AimAccessibility.instance == null) msgs.add("⚠ acessibilidade inativa")
        tvPerms.text = msgs.joinToString("\n")
    }

    override fun onResume() {
        super.onResume()
        checkPermissionStatus()
    }
}
