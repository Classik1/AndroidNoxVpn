package app.nox.vpn.engine

import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import androidx.core.net.toUri
import android.util.Base64
import timber.log.Timber

object HiddifyConfigGenerator {

    const val TAG = "HiddifyConfigGenerator"

    /**
     * Преобразует vless/ss/trojan/mieru ссылку или JSON в формат для Hiddify Core
     */
    fun generateConfig(configStr: String): String {
        val trimmed = configStr.trim()
        HiddifyDiagnostics.event(
            source = TAG,
            message = "generateConfig: length=${trimmed.length}, JSON=${trimmed.startsWith("{")}",
        )

        // Проверяем, не передан ли JSON-конфиг Mieru
        if (trimmed.startsWith("{")) {
            try {
                val json = JSONObject(trimmed)
                if (json.has("profiles") || json.has("activeProfile")) {
                    Timber.tag(TAG).d("Detected Mieru JSON format!")
                    return generateMieruFromJson(json)
                }
            } catch (e: Exception) {
                HiddifyDiagnostics.failure(
                    source = TAG,
                    operation = "разбор JSON; попытка разбора URI",
                    error = e,
                )
            }
            return trimmed
        }

        try {
            val uri = trimmed.toUri()
            HiddifyDiagnostics.event(
                source = TAG,
                message = "протокол: " + when (uri.scheme) {
                    "vless", "ss", "trojan", "mieru", "mierus" -> uri.scheme
                    else -> "неподдерживаемый"
                },
            )
            return when (uri.scheme) {
                "vless" -> generateVless(uri)
                "ss" -> generateShadowsocks(uri)
                "trojan" -> generateTrojan(uri)
                "mieru", "mierus" -> generateMieruFromUri(uri)
                else -> throw Exception("Unsupported protocol: ${uri.scheme}")
            }
        } catch (e: Exception) {
            HiddifyDiagnostics.failure(
                source = TAG,
                operation = "генерация конфига URI",
                error = e,
            )
            return JSONObject().put("error", e.message).toString()
        }
    }

    /**
     * Парсер JSON-конфига Mieru
     */
    private fun generateMieruFromJson(json: JSONObject): String {
        val profiles = json.optJSONArray("profiles") ?: JSONArray()
        val activeProfileName = json.optString("activeProfile", "default")
        var selectedProfile: JSONObject? = null

        for (i in 0 until profiles.length()) {
            val profile = profiles.optJSONObject(i) ?: continue
            if (profile.optString("profileName") == activeProfileName) {
                selectedProfile = profile
                break
            }
        }
        if (selectedProfile == null && profiles.length() > 0) {
            selectedProfile = profiles.optJSONObject(0)
        }
        if (selectedProfile == null) {
            throw Exception("No profile found in Mieru config")
        }

        val user = selectedProfile.optJSONObject("user")
        val username = user?.optString("name", "")?.trim() ?: ""
        val password = user?.optString("password", "")?.trim() ?: ""

        val servers = selectedProfile.optJSONArray("servers")
        val firstServer = servers?.optJSONObject(0)
        val host = (firstServer?.optString("ipAddress")?.takeIf { it.isNotEmpty() }
            ?: firstServer?.optString("domainName")?.takeIf { it.isNotEmpty() }
            ?: firstServer?.optString("host")
            ?: "").trim()

        val portBindings = firstServer?.optJSONArray("portBindings")
        val firstBinding = portBindings?.optJSONObject(0)
        val port = firstBinding?.optInt("port", 0) ?: 0

        val proxy = JSONObject().apply {
            put("type", "mieru")
            put("tag", "proxy")
            put("server", host)
            put("server_port", if (port > 0) port else 9000)
            put("username", username)
            put("password", password)
        }

        return buildMieruRootConfig(proxy, host)
    }

    private fun generateMieruFromUri(uri: Uri): String {
        val userInfo = uri.userInfo ?: ""
        val username = if (userInfo.contains(":")) userInfo.substringBefore(":") else userInfo
        val password = if (userInfo.contains(":")) userInfo.substringAfter(":") else ""
        val host = (uri.host ?: "").trim()
        val port = if (uri.port > 0) uri.port else 9000

        val proxy = JSONObject().apply {
            put("type", "mieru")
            put("tag", "proxy")
            put("server", host)
            put("server_port", port)
            put("username", username.trim())
            put("password", password.trim())
        }

        return buildMieruRootConfig(proxy, host)
    }

    private fun buildMieruRootConfig(proxy: JSONObject, serverHost: String): String {
        val root = JSONObject()

        root.put("log", JSONObject().apply {
            put("level", "debug")
            put("timestamp", true)
        })

        root.put("dns", JSONObject().apply {
            put("servers", JSONArray().apply {
                put(JSONObject().apply {
                    put("type", "udp")
                    put("tag", "dns-direct")
                    put("server", "8.8.8.8")
                })
            })
            put("strategy", "ipv4_only")
        })

        root.put("inbounds", JSONArray().put(JSONObject().apply {
            put("type", "tun")
            put("tag", "tun-in")
            put("address", JSONArray().put("172.19.0.1/30"))
            put("mtu", 1400)
            put("auto_route", true)
            put("strict_route", false)
            put("stack", "gvisor")
        }))

        val outbounds = JSONArray().apply {
            put(proxy)
            put(JSONObject().put("type", "direct").put("tag", "direct"))
        }
        root.put("outbounds", outbounds)

        val rules = JSONArray().apply {
            put(JSONObject().apply {
                put("action", "sniff")
            })
            put(JSONObject().apply {
                put("protocol", "dns")
                put("action", "hijack-dns")
            })

            // Сброс QUIC без генерации ошибки в сокет
            put(JSONObject().apply {
                put("network", "udp")
                put("port", JSONArray().put(443))
                put("action", "reject")
                put("method", "drop")
            })

            // Прямой маршрут до самого IP сервера Mieru (защита от петли)
            if (serverHost.matches(Regex("""^\d{1,3}\.\d{1,3}\.\d{1,3}\.\d{1,3}$"""))) {
                put(JSONObject().apply {
                    put("ip_cidr", JSONArray().put("$serverHost/32"))
                    put("outbound", "direct")
                })
            }
        }

        root.put("route", JSONObject().apply {
            put("rules", rules)
            put("final", "proxy")
            put("default_domain_resolver", "dns-direct")
        })

        val res = root.toString(2)
        HiddifyDiagnostics.event(
            source = TAG,
            message = "конфиг Mieru сформирован: length=${res.length}",
        )
        return res
    }

    private fun generateTrojan(uri: Uri): String {
        val password = uri.userInfo ?: ""
        val host = uri.host ?: ""
        val port = if (uri.port > 0) uri.port else 443
        val security = uri.getQueryParameter("security") ?: "tls"
        val sni = uri.getQueryParameter("sni") ?: ""
        val fp = uri.getQueryParameter("fp") ?: "chrome"
        val pbk = uri.getQueryParameter("pbk") ?: ""
        val sid = uri.getQueryParameter("sid") ?: ""

        val type = uri.getQueryParameter("type") ?: "tcp"
        require(type in listOf("tcp", "raw", "ws", "grpc", "httpupgrade")) {
            "Транспорт $type не поддерживается Hiddify; требуется Xray."
        }
        val path = uri.getQueryParameter("path") ?: ""
        val hostHeader = uri.getQueryParameter("host") ?: ""
        val serviceName = uri.getQueryParameter("serviceName") ?: ""

        val root = JSONObject()

        root.put("log", JSONObject().apply {
            put("level", "debug")
            put("timestamp", true)
        })

        root.put("dns", JSONObject().apply {
            put("servers", JSONArray().apply {
                put(JSONObject().apply {
                    put("type", "https")
                    put("tag", "dns-remote")
                    put("server", "8.8.8.8")
                    put("detour", "proxy")
                })
                put(JSONObject().apply {
                    put("type", "udp")
                    put("tag", "dns-direct")
                    put("server", "8.8.8.8")
                })
            })
            put("strategy", "ipv4_only")
        })

        root.put("inbounds", JSONArray().put(JSONObject().apply {
            put("type", "tun")
            put("tag", "tun-in")
            put("address", JSONArray().put("172.19.0.1/30"))
            put("mtu", 1400)
            put("auto_route", true)
            put("strict_route", false)
            put("stack", "gvisor")
        }))

        val outbounds = JSONArray()

        val proxy = JSONObject().apply {
            put("type", "trojan")
            put("tag", "proxy")
            put("server", host)
            put("server_port", port)
            put("password", password)

            val serverName = if (sni.isNotEmpty()) sni else host

            if (security == "reality" || security == "tls" || security == "xtls" || security.isEmpty()) {
                val tls = JSONObject().apply {
                    put("enabled", true)
                    put("server_name", serverName)
                    put("utls", JSONObject().apply {
                        put("enabled", true)
                        put("fingerprint", if (fp.isNotEmpty()) fp else "chrome")
                    })
                    if (security == "reality") {
                        put("reality", JSONObject().apply {
                            put("enabled", true)
                            put("public_key", pbk)
                            put("short_id", sid)
                        })
                    }
                }
                put("tls", tls)
            }

            if (type == "ws") {
                put("transport", JSONObject().apply {
                    put("type", "ws")
                    if (path.isNotEmpty()) put("path", path)
                    if (hostHeader.isNotEmpty()) {
                        put("headers", JSONObject().put("Host", hostHeader))
                    }
                })
            } else if (type == "grpc") {
                put("transport", JSONObject().apply {
                    put("type", "grpc")
                    if (serviceName.isNotEmpty()) put("service_name", serviceName)
                })
            } else if (type == "httpupgrade") {
                put("transport", JSONObject().apply {
                    put("type", "httpupgrade")
                    if (path.isNotEmpty()) put("path", path)
                    if (hostHeader.isNotEmpty()) put("host", hostHeader)
                })
            }
        }

        outbounds.put(proxy)
        outbounds.put(JSONObject().put("type", "direct").put("tag", "direct"))

        root.put("outbounds", outbounds)

        val rules = JSONArray().apply {
            put(JSONObject().apply {
                put("action", "sniff")
            })
            put(JSONObject().apply {
                put("protocol", "dns")
                put("action", "hijack-dns")
            })
            if (host.matches(Regex("""^\d{1,3}\.\d{1,3}\.\d{1,3}\.\d{1,3}$"""))) {
                put(JSONObject().apply {
                    put("ip_cidr", JSONArray().put("$host/32"))
                    put("outbound", "direct")
                })
            }
        }

        root.put("route", JSONObject().apply {
            put("rules", rules)
            put("final", "proxy")
            put("default_domain_resolver", "dns-direct")
        })

        return root.toString(2)
    }

    private fun generateVless(uri: Uri): String {
        val uuid = uri.userInfo ?: ""
        val host = uri.host ?: ""
        val port = if (uri.port > 0) uri.port else 443
        val security = uri.getQueryParameter("security") ?: "none"
        val sni = uri.getQueryParameter("sni") ?: ""
        val fp = uri.getQueryParameter("fp") ?: "chrome"
        val flow = uri.getQueryParameter("flow") ?: ""

        // Параметры транспорта (gRPC / WebSocket / HTTPUpgrade)
        val type = uri.getQueryParameter("type") ?: uri.getQueryParameter("transport") ?: "tcp"
        require(type in listOf("tcp", "raw", "ws", "grpc", "httpupgrade")) {
            "Транспорт $type не поддерживается Hiddify; требуется Xray."
        }
        val path = uri.getQueryParameter("path") ?: ""
        val hostHeader = uri.getQueryParameter("host") ?: uri.getQueryParameter("authority") ?: ""
        val serviceName = uri.getQueryParameter("serviceName") ?: uri.getQueryParameter("service_name") ?: ""

        // Параметры Reality
        val pbk = uri.getQueryParameter("pbk") ?: ""
        val sid = uri.getQueryParameter("sid") ?: ""

        val root = JSONObject()

        root.put("log", JSONObject().apply {
            put("level", "debug")
            put("timestamp", true)
        })

        root.put("dns", JSONObject().apply {
            put("servers", JSONArray().apply {
                put(JSONObject().apply {
                    put("type", "https")
                    put("tag", "dns-remote")
                    put("server", "8.8.8.8")
                    put("detour", "proxy")
                })
                put(JSONObject().apply {
                    put("type", "https")
                    put("tag", "dns-backup")
                    put("server", "1.1.1.1")
                    put("detour", "proxy")
                })
                put(JSONObject().apply {
                    put("type", "udp")
                    put("tag", "dns-direct")
                    put("server", "8.8.8.8")
                })
            })
            put("strategy", "ipv4_only")
        })

        root.put("inbounds", JSONArray().put(JSONObject().apply {
            put("type", "tun")
            put("tag", "tun-in")
            put("address", JSONArray().put("172.19.0.1/30"))
            put("mtu", 1400)
            put("auto_route", true)
            put("strict_route", false)
            put("stack", "gvisor")
        }))

        val outbounds = JSONArray()

        val proxy = JSONObject().apply {
            put("type", "vless")
            put("tag", "proxy")
            put("server", host)
            put("server_port", port)
            put("uuid", uuid)
            put("packet_encoding", "xudp")

            // xtls-rprx-vision допустим ТОЛЬКО на прямом TCP, с gRPC/ws его быть не должно
            if (flow.isNotEmpty() && (type == "tcp" || type.isEmpty())) {
                put("flow", flow)
            }

            // Настройка TLS / Reality
            if (security == "reality" || security == "tls" || security == "xtls") {
                val tls = JSONObject().apply {
                    put("enabled", true)
                    val serverName = if (sni.isNotEmpty()) sni else host
                    put("server_name", serverName)

                    put("utls", JSONObject().apply {
                        put("enabled", true)
                        put("fingerprint", if (fp.isNotEmpty()) fp else "chrome")
                    })

                    if (security == "reality") {
                        put("reality", JSONObject().apply {
                            put("enabled", true)
                            put("public_key", pbk)
                            put("short_id", sid)
                        })
                    }
                }
                put("tls", tls)
            }

            // Настройка транспортного протокола (gRPC, WS, HTTPUpgrade)
            when (type.lowercase()) {
                "grpc" -> {
                    put("transport", JSONObject().apply {
                        put("type", "grpc")
                        if (serviceName.isNotEmpty()) {
                            put("service_name", serviceName)
                        }
                    })
                }
                "ws" -> {
                    put("transport", JSONObject().apply {
                        put("type", "ws")
                        if (path.isNotEmpty()) put("path", path)
                        if (hostHeader.isNotEmpty()) {
                            put("headers", JSONObject().put("Host", hostHeader))
                        }
                    })
                }
                "httpupgrade" -> {
                    put("transport", JSONObject().apply {
                        put("type", "httpupgrade")
                        if (path.isNotEmpty()) put("path", path)
                        if (hostHeader.isNotEmpty()) put("host", hostHeader)
                    })
                }
            }
        }

        outbounds.put(proxy)
        outbounds.put(JSONObject().put("type", "direct").put("tag", "direct"))

        root.put("outbounds", outbounds)

        val rules = JSONArray().apply {
            put(JSONObject().apply {
                put("action", "sniff")
            })
            put(JSONObject().apply {
                put("protocol", "dns")
                put("action", "hijack-dns")
            })

            // Сброс QUIC (UDP 443)
            put(JSONObject().apply {
                put("network", "udp")
                put("port", JSONArray().put(443))
                put("action", "reject")
                put("method", "drop")
            })

            // Прямой маршрут до самого IP сервера (защита от петли маршрутизации)
            if (host.matches(Regex("""^\d{1,3}\.\d{1,3}\.\d{1,3}\.\d{1,3}$"""))) {
                put(JSONObject().apply {
                    put("ip_cidr", JSONArray().put("$host/32"))
                    put("outbound", "direct")
                })
            }
        }

        root.put("route", JSONObject().apply {
            put("rules", rules)
            put("final", "proxy")
            put("default_domain_resolver", "dns-direct")
        })

        val res = root.toString(2)
        HiddifyDiagnostics.event(
            source = TAG,
            message = "конфиг VLESS сформирован: length=${res.length}",
        )
        return res
    }

    private fun generateShadowsocks(uri: Uri): String {
        val host = uri.host ?: ""
        val port = uri.port

        // Декодируем userInfo (метод:пароль) из Base64
        val decodedUserInfo = try {
            String(Base64.decode(uri.userInfo ?: "", Base64.DEFAULT))
        } catch (e: Exception) {
            throw Exception("Invalid SS Base64")
        }

        val parts = decodedUserInfo.split(":", limit = 2)
        if (parts.size < 2) throw Exception("Invalid SS userinfo format")

        val method = parts[0]
        val password = parts[1]

        val root = JSONObject()

        root.put("log", JSONObject().apply {
            put("level", "debug")
            put("timestamp", true)
        })

        root.put("dns", JSONObject().apply {
            put("servers", JSONArray().apply {
                put(JSONObject().apply {
                    put("type", "udp")
                    put("tag", "dns-remote")
                    put("server", "8.8.8.8")
                    put("detour", "proxy")
                })
                put(JSONObject().apply {
                    put("type", "udp")
                    put("tag", "dns-direct")
                    put("server", "8.8.8.8")
                })
            })
            put("strategy", "ipv4_only")
        })

        root.put("inbounds", JSONArray().put(JSONObject().apply {
            put("type", "tun")
            put("tag", "tun-in")
            put("address", JSONArray().put("172.19.0.1/30"))
            put("auto_route", true)
            put("strict_route", false)
            put("stack", "gvisor")
        }))

        val outbounds = JSONArray()
        val proxy = JSONObject().apply {
            put("type", "shadowsocks")
            put("tag", "proxy")
            put("server", host)
            put("server_port", port)
            put("method", method)
            put("password", password)
        }

        outbounds.put(proxy)
        outbounds.put(JSONObject().put("type", "direct").put("tag", "direct"))
        root.put("outbounds", outbounds)

        val rules = JSONArray().apply {
            put(JSONObject().apply {
                put("action", "sniff")
            })
            put(JSONObject().apply {
                put("protocol", "dns")
                put("action", "hijack-dns")
            })
            if (host.matches(Regex("""^\d{1,3}\.\d{1,3}\.\d{1,3}\.\d{1,3}$"""))) {
                put(JSONObject().apply {
                    put("ip_cidr", JSONArray().put("$host/32"))
                    put("outbound", "direct")
                })
            }
        }

        root.put("route", JSONObject().apply {
            put("rules", rules)
            put("final", "proxy")
            put("default_domain_resolver", "dns-direct")
        })

        return root.toString(2)
    }
}
