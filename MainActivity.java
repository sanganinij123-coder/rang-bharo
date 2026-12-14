package com.rangbharo.puzzle;

import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import com.getcapacitor.BridgeActivity;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.util.Collections;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONObject;

// Small UDP bridge so the game can talk to other phones on the same WiFi / hotspot.
public class MainActivity extends BridgeActivity {
    private static final int PORT = 47777;
    private DatagramSocket socket;
    private final ExecutorService sender = Executors.newSingleThreadExecutor();

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        final WebView web = getBridge().getWebView();
        web.addJavascriptInterface(new Net(), "NativeNet");
        web.reload(); // the interface becomes visible on the next page load
        new Thread(new Runnable() {
            public void run() {
                try {
                    socket = new DatagramSocket(null);
                    socket.setReuseAddress(true);
                    socket.setBroadcast(true);
                    socket.bind(new InetSocketAddress(PORT));
                    byte[] buf = new byte[60000];
                    while (!socket.isClosed()) {
                        DatagramPacket p = new DatagramPacket(buf, buf.length);
                        socket.receive(p);
                        String ip = p.getAddress().getHostAddress();
                        String msg = new String(p.getData(), 0, p.getLength(), "UTF-8");
                        final String js = "window.onNet&&onNet(" + JSONObject.quote(ip) + "," + JSONObject.quote(msg) + ")";
                        runOnUiThread(new Runnable() {
                            public void run() { web.evaluateJavascript(js, null); }
                        });
                    }
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }
        }).start();
    }

    private void post(final String ip, final String msg) {
        sender.execute(new Runnable() {
            public void run() {
                try {
                    byte[] data = msg.getBytes("UTF-8");
                    socket.send(new DatagramPacket(data, data.length, InetAddress.getByName(ip), PORT));
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }
        });
    }

    class Net {
        @JavascriptInterface
        public void send(String ip, String msg) { post(ip, msg); }

        @JavascriptInterface
        public void broadcast(String msg) {
            post("255.255.255.255", msg);
            try {
                for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                    for (InterfaceAddress a : n.getInterfaceAddresses()) {
                        if (a.getBroadcast() != null) post(a.getBroadcast().getHostAddress(), msg);
                    }
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }

    @Override
    public void onDestroy() {
        if (socket != null) socket.close();
        super.onDestroy();
    }
}
