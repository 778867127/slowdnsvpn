package com.yemen.slowdns

import android.content.Intent
import android.net.VpnService
import android.os.ParcelFileDescriptor
import java.io.File

class SlowDnsVpnService : VpnService() {

    private var vpnInterface: ParcelFileDescriptor? = null
    private var dnsttProcess: Process? = null
    private var tun2socksProcess: Process? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "STOP") {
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
        stopProcessesOnly()

        val nativeDir = applicationInfo.nativeLibraryDir
        val dnsttBin = File(nativeDir, "libdnstt.so").absolutePath
        val tun2socksBin = File(nativeDir, "libhev-socks5-tunnel.so").absolutePath

        // 1. تشغيل عميل dnstt محلياً على 127.0.0.1:7000
        val dnsttCmd = listOf(
            dnsttBin,
            "-udp", "$dnsIp:53",
            "-pubkey", pubKey,
            domain,
            "127.0.0.1:7000"
        )
        dnsttProcess = ProcessBuilder(dnsttCmd).redirectErrorStream(true).start()

        // 2. إنشاء واجهة VpnService ومنع DNS Loop
        val builder = Builder()
            .setSession("SlowDNS Tunnel")
            .setMtu(1280)
            .addAddress("10.0.0.2", 32)
            .addRoute("0.0.0.0", 0)
            .addDnsServer("1.1.1.1")

        builder.addDisallowedApplication(packageName)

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

        val pfd = builder.establish() ?: return
        vpnInterface = pfd

        // 3. إنشاء ملف إعدادات hev-socks5-tunnel وربطه بـ fd والمنفذ المحلي
        val cfgFile = File(filesDir, "tun2socks.yml")
        cfgFile.writeText(
            """
            tunnel:
              mtu: 1280
            socks5:
              address: 127.0.0.1
              port: 7000
              udp: udp
            misc:
              task-stack-size: 81920
              tcp-buffer-size: 131072
              connect-timeout: 10
              read-write-timeout: 60
            """.trimIndent()
        )

        val tunCmd = listOf(
            tun2socksBin,
            "--config", cfgFile.absolutePath,
            "--tun-fd", pfd.fd.toString()
        )
        tun2socksProcess = ProcessBuilder(tunCmd).redirectErrorStream(true).start()
    }

    private fun stopProcessesOnly() {
        tun2socksProcess?.destroyForcibly()
        tun2socksProcess = null
        dnsttProcess?.destroyForcibly()
        dnsttProcess = null
        try {
            vpnInterface?.close()
        } catch (_: Exception) { }
        vpnInterface = null
    }

    private fun stopVpn() {
        stopProcessesOnly()
        stopSelf()
    }

    override fun onDestroy() {
        stopVpn()
        super.onDestroy()
    }
}
