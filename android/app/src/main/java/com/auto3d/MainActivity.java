package com.auto3d;

import android.app.Activity;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;

import java.net.Inet4Address;
import java.net.NetworkInterface;
import java.util.Collections;

public class MainActivity extends Activity {
    private WebView webView;
    private LocalGameServer localGameServer;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        webView = new WebView(this);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        webView.setOverScrollMode(WebView.OVER_SCROLL_NEVER);
        localGameServer = new LocalGameServer();
        webView.addJavascriptInterface(new LocalBridge(), "Android");
        setContentView(webView);
        webView.loadUrl("file:///android_asset/index.html");
    }

    private final class LocalBridge {
        @JavascriptInterface
        public String startHost() {
            try {
                localGameServer.start();
                return getLocalAddress();
            } catch (Exception exception) {
                localGameServer.stop();
                return "ERROR: " + exception.getMessage();
            }
        }

        @JavascriptInterface
        public void stopHost() {
            localGameServer.stop();
        }
    }

    private String getLocalAddress() throws Exception {
        String fallback = null;
        for (NetworkInterface network : Collections.list(NetworkInterface.getNetworkInterfaces())) {
            if (!network.isUp() || network.isLoopback()) {
                continue;
            }
            for (java.net.InetAddress address : Collections.list(network.getInetAddresses())) {
                if (address instanceof Inet4Address && address.isSiteLocalAddress()) {
                    String ip = address.getHostAddress();
                    String name = network.getName().toLowerCase(java.util.Locale.ROOT);
                    if (name.startsWith("wlan") || name.contains("wifi")) {
                        return ip;
                    }
                    if (fallback == null) {
                        fallback = ip;
                    }
                }
            }
        }
        if (fallback != null) {
            return fallback;
        }
        throw new IllegalStateException("Conéctate a una red Wi-Fi e inténtalo de nuevo.");
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        if (localGameServer != null) {
            localGameServer.stop();
        }
        if (webView != null) {
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }
}
