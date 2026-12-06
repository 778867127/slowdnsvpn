package com.yemen.slowdns

import android.content.Intent
import android.net.VpnService
import android.os.ParcelFileDescriptor
import java.io.File

class SlowDnsVpnService : VpnService() {

    private var vpnInterface: ParcelFileDescriptor? = null
    private var dnsttProcess: Process? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        if (action == "STOP") {
            stopVpn()
            return START_NOT_STICKY
        }

        val dnsResolver = intent?.getStringExtra("DNS_IP") ?: "82.114.160.1"
        val nsDomain = intent?.getStringExtra("NS_DOMAIN") ?: "ns.example.com"
        val pubKey = intent?.getStringExtra("PUB_KEY") ?: ""
        val splitApps = intent?.getBooleanExtra("SPLIT_APPS", true) ?: true

        startSlowDnsTunnel(dnsResolver, nsDomain, pubKey, splitApps)
        return START_STICKY
    }

    private fun startSlowDnsTunnel(dnsIp: String, domain: String, pubKey: String, splitApps: Boolean) {
        val nativeDir = applicationInfo.nativeLibraryDir
        val dnsttBin = File(nativeDir, "libdnstt.so").absolutePath

        // 1. تشغيل عميل dnstt محلياً على منفذ 127.0.0.1:7000
        val cmd = listOf(
            dnsttBin,
            "-udp", "$dnsIp:53",
            "-pubkey", pubKey,
            domain,
            "127.0.0.1:7000"
        )
        dnsttProcess = ProcessBuilder(cmd).redirectErrorStream(true).start()

        // 2. إنشاء واجهة VPN ومنع حلقة التوجيه
        val builder = Builder()
            .setSession("SlowDNS Tunnel")
            .setMtu(1280)
            .addAddress("10.0.0.2", 32)
            .addRoute("0.0.0.0", 0)
            .addDnsServer("1.1.1.1")

        // استثناء التطبيق نفسه لمنع DNS Loop
        builder.addDisallowedApplication(packageName)

        // التوجيه الانتقائي للتطبيقات المحددة
        if (splitApps) {
            val targetApps = listOf(
                "com.instagram.android",
                "org.telegram.messenger",
                "com.whatsapp",
                "com.google.android.gms"
            )
            for (pkg in targetApps) {
                try {
                    builder.addAllowedApplication(pkg)
                } catch (_: Exception) { }
            }
        }

        vpnInterface = builder.establish()
        // هنا يتم تمرير vpnInterface.fd إلى محرك tun2socks المتصل بمنفذ 127.0.0.1:7000 (أو نفق SSH المحلي)
    }

    private fun stopVpn() {
        dnsttProcess?.destroy()
        dnsttProcess = null
        vpnInterface?.close()
        vpnInterface = null
        stopSelf()
    }

    override fun onDestroy() {
        stopVpn()
        super.onDestroy()
    }
}
