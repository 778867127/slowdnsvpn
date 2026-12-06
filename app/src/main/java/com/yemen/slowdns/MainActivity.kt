package com.yemen.slowdns

import android.app.Activity
import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import android.widget.*
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private lateinit var etDns: EditText
    private lateinit var etDomain: EditText
    private lateinit var etPubKey: EditText
    private lateinit var cbSplit: CheckBox

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 40, 40, 40)
        }

        etDns = EditText(this).apply {
            hint = "DNS Resolver (مثال: 82.114.160.1 أو 195.94.0.35)"
            setText("82.114.160.1")
        }
        etDomain = EditText(this).apply {
            hint = "Nameserver Domain (مثال: ns.domain.com)"
        }
        etPubKey = EditText(this).apply {
            hint = "Server Public Key (Hex)"
        }
        cbSplit = CheckBox(this).apply {
            text = "توجيه تطبيقات محددة فقط (Instagram, Telegram, WhatsApp, Play Services)"
            isChecked = true
        }

        val btnStart = Button(this).apply {
            text = "اتصال SlowDNS"
            setOnClickListener { prepareAndStartVpn() }
        }
        val btnStop = Button(this).apply {
            text = "إيقاف"
            setOnClickListener {
                val intent = Intent(this@MainActivity, SlowDnsVpnService::class.java).apply {
                    action = "STOP"
                }
                startService(intent)
            }
        }

        layout.addView(etDns)
        layout.addView(etDomain)
        layout.addView(etPubKey)
        layout.addView(cbSplit)
        layout.addView(btnStart)
        layout.addView(btnStop)
        setContentView(layout)
    }

    private fun prepareAndStartVpn() {
        val intent = VpnService.prepare(this)
        if (intent != null) {
            startActivityForResult(intent, 100)
        } else {
            onActivityResult(100, Activity.RESULT_OK, null)
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 100 && resultCode == Activity.RESULT_OK) {
            val serviceIntent = Intent(this, SlowDnsVpnService::class.java).apply {
                putExtra("DNS_IP", etDns.text.toString().trim())
                putExtra("NS_DOMAIN", etDomain.text.toString().trim())
                putExtra("PUB_KEY", etPubKey.text.toString().trim())
                putExtra("SPLIT_APPS", cbSplit.isChecked)
            }
            startService(serviceIntent)
        }
    }
}
