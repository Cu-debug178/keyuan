package cn.edu.haust.campusassistant.core.network

import org.junit.Assert.*
import org.junit.Test
import java.net.ServerSocket
import kotlin.concurrent.thread
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList

class DeviceAuthInterceptorTest {
    private fun scenario(code:String, expected:Int) {
        val server=ServerSocket(0,5,java.net.InetAddress.getByName("127.0.0.1"))
        val calls=CopyOnWriteArrayList<String>()
        val replacement="cc_dev_"+"a".repeat(43)
        val worker=thread(isDaemon=true) {
            repeat(expected) {
                server.accept().use { x ->
                    val reader=x.getInputStream().bufferedReader()
                    val register=reader.readLine().contains("/register")
                    val headers=generateSequence { reader.readLine() }.takeWhile { it.isNotEmpty() }.toList()
                    calls.add(headers.find { it.startsWith("Authorization:") }?.substringAfter(": ") ?: "none")
                    val size=headers.find {it.startsWith("Content-Length:")}?.substringAfter(": ")?.toInt() ?: 0
                    repeat(size) { reader.read() }
                    val body=if(register) """{"deviceToken":"$replacement"}""" else """{"code":"$code"}"""
                    val status=if(register) "200 OK" else "401 Denied"
                    x.getOutputStream().write(("HTTP/1.1 $status\r\nConnection: close\r\nContent-Length: "+body.length+"\r\n\r\n$body").toByteArray())
                }
            }
        }
        try {
            var token:String?="cc_dev_"+"x".repeat(43)
            val api=ChargeApi("http://127.0.0.1:"+server.localPort+"/api/v1/",{ token },{ token=it })
            assertThrows(HttpFailure::class.java){api.call("stations")}
            assertEquals(expected,calls.size)
            if(expected==3) {
                assertEquals("none",calls[1])
                assertEquals("Bearer $replacement",calls.last())
                assertEquals(replacement,token)
            }
        } finally {server.close();worker.join(1000)}
    }
    @Test fun retriesOnlyOnce() = scenario("DEVICE_INVALID",3)
    @Test fun revocationIsTerminal() = scenario("DEVICE_REVOKED",1)

    @Test
    fun rejectsNonChargeHostBeforeReadingTokenOrTouchingNetwork() {
        var readCalls = 0
        var networkCalls = 0
        val interceptor = DeviceAuthInterceptor(
            base = okhttp3.HttpUrl.Builder()
                .scheme("https")
                .host("charge.qianze.top")
                .encodedPath("/api/v1/")
                .build(),
            read = { readCalls++; "cc_dev_" + "x".repeat(43) },
            save = {},
        )
        val client = okhttp3.OkHttpClient.Builder()
            .addInterceptor(interceptor)
            .addInterceptor { chain ->
                networkCalls++
                okhttp3.Response.Builder()
                    .request(chain.request())
                    .protocol(okhttp3.Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .build()
            }
            .build()
        val req = okhttp3.Request.Builder().url("https://jwc.haust.edu.cn/tzgg.htm").build()
        val err = assertThrows(java.io.IOException::class.java) {
            client.newCall(req).execute()
        }
        assertEquals("非充电服务地址", err.message)
        assertEquals(0, readCalls)
        assertEquals(0, networkCalls)
    }
}
