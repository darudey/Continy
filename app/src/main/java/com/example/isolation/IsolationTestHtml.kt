package com.example.isolation

import org.json.JSONObject

object IsolationTestHtml {

    const val TEST_PAGE_URL = "https://appassets.androidplatform.net/isolation/index.html"
    const val LAUNCHPAD_URL_A = "https://appassets.androidplatform.net/launchpad/browser1.html"
    const val LAUNCHPAD_URL_B = "https://appassets.androidplatform.net/launchpad/browser2.html"

    fun launchpadHtml(browserLabel: String, profileName: String, accentHex: String): String = """
        <!DOCTYPE html>
        <html lang="en">
        <head>
          <meta charset="utf-8" />
          <meta name="viewport" content="width=device-width, initial-scale=1.0" />
          <title>$browserLabel Launchpad</title>
          <style>
            * { box-sizing: border-box; -webkit-tap-highlight-color: transparent; }
            body {
              margin: 0;
              padding: 14px 10px 18px 10px;
              min-height: 100vh;
              background:
                radial-gradient(circle at 18% 0%, ${accentHex}22 0%, transparent 55%),
                #0B0E14;
              color: #F1F5F9;
              font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
            }
            .header {
              margin-bottom: 12px;
            }
            .badge {
              display: inline-flex;
              align-items: center;
              gap: 6px;
              font-size: 10px;
              font-weight: 700;
              letter-spacing: 0.5px;
              text-transform: uppercase;
              color: $accentHex;
              background: ${accentHex}18;
              border: 1px solid ${accentHex}55;
              border-radius: 999px;
              padding: 3px 9px;
              margin-bottom: 8px;
            }
            .dot {
              width: 6px;
              height: 6px;
              border-radius: 50%;
              background: #34D399;
              box-shadow: 0 0 6px #34D399;
            }
            h2 {
              margin: 0 0 3px 0;
              font-size: 15px;
              font-weight: 700;
              letter-spacing: -0.2px;
            }
            p {
              margin: 0;
              font-size: 11px;
              color: #94A3B8;
              line-height: 1.4;
            }
            .grid {
              display: flex;
              flex-direction: column;
              gap: 7px;
            }
            a.card {
              display: flex;
              align-items: center;
              gap: 10px;
              text-decoration: none;
              background: linear-gradient(135deg, #161C26 0%, #11161F 100%);
              border: 1px solid #263142;
              border-radius: 12px;
              padding: 10px 10px;
              color: #F1F5F9;
              transition: transform 0.12s ease, border-color 0.12s ease;
            }
            a.card:active {
              transform: scale(0.98);
              border-color: $accentHex;
              background: #1B2332;
            }
            .glyph {
              flex-shrink: 0;
              width: 30px;
              height: 30px;
              border-radius: 9px;
              display: flex;
              align-items: center;
              justify-content: center;
              background: ${accentHex}1A;
              border: 1px solid ${accentHex}44;
              color: $accentHex;
              font-size: 13px;
              font-weight: 800;
            }
            .meta {
              flex: 1;
              min-width: 0;
            }
            .name {
              font-size: 13px;
              font-weight: 700;
              line-height: 1.2;
              white-space: nowrap;
              overflow: hidden;
              text-overflow: ellipsis;
            }
            .url {
              font-size: 10px;
              color: #64748B;
              margin-top: 2px;
              white-space: nowrap;
              overflow: hidden;
              text-overflow: ellipsis;
            }
            .chev {
              color: #475569;
              font-size: 14px;
              font-weight: 700;
            }
            .tip {
              margin-top: 12px;
              padding: 8px 10px;
              border-radius: 10px;
              background: #121721;
              border: 1px dashed #253041;
              font-size: 10px;
              color: #94A3B8;
              line-height: 1.4;
            }
            .tip strong { color: $accentHex; }
          </style>
        </head>
        <body>
          <div class="header">
            <div class="badge"><span class="dot"></span>$browserLabel • $profileName</div>
            <h2>Isolated AI Workspace</h2>
            <p>Private cookies &amp; sessions locked to $profileName.</p>
          </div>
          <div class="grid">
            <a class="card" href="https://gemini.google.com/app">
              <div class="glyph">&#10022;</div>
              <div class="meta">
                <div class="name">Google Gemini</div>
                <div class="url">gemini.google.com</div>
              </div>
              <div class="chev">&rsaquo;</div>
            </a>
            <a class="card" href="https://chatgpt.com/">
              <div class="glyph">&#9678;</div>
              <div class="meta">
                <div class="name">ChatGPT</div>
                <div class="url">chatgpt.com</div>
              </div>
              <div class="chev">&rsaquo;</div>
            </a>
            <a class="card" href="https://claude.ai/new">
              <div class="glyph">&#10035;</div>
              <div class="meta">
                <div class="name">Claude</div>
                <div class="url">claude.ai</div>
              </div>
              <div class="chev">&rsaquo;</div>
            </a>
            <a class="card" href="https://www.perplexity.ai/">
              <div class="glyph">&#9670;</div>
              <div class="meta">
                <div class="name">Perplexity</div>
                <div class="url">perplexity.ai</div>
              </div>
              <div class="chev">&rsaquo;</div>
            </a>
            <a class="card" href="https://chat.deepseek.com/">
              <div class="glyph">&#9672;</div>
              <div class="meta">
                <div class="name">DeepSeek</div>
                <div class="url">chat.deepseek.com</div>
              </div>
              <div class="chev">&rsaquo;</div>
            </a>
          </div>
          <div class="tip">
            <strong>Tip:</strong> Tap the header bar above to expand full-screen, or drag the center divider to resize.
          </div>
        </body>
        </html>
    """.trimIndent()

    const val COOKIE_KEY_A = "bridge_test_A"
    const val COOKIE_VAL_A = "profile_A_secret"
    const val COOKIE_KEY_B = "bridge_test_B"
    const val COOKIE_VAL_B = "profile_B_secret"

    const val LS_KEY_A = "bridge_storage_A"
    const val LS_VAL_A = "profile_A_data"
    const val LS_KEY_B = "bridge_storage_B"
    const val LS_VAL_B = "profile_B_data"

    const val IDB_DB_NAME = "dualbridge_isolation_db"
    const val IDB_STORE_NAME = "records"
    const val IDB_KEY_A = "record_A"
    const val IDB_VAL_A = "profile_A_idb_record"
    const val IDB_KEY_B = "record_B"
    const val IDB_VAL_B = "profile_B_idb_record"

    val HTML: String = """
        <!DOCTYPE html>
        <html lang="en">
        <head>
          <meta charset="utf-8" />
          <meta name="viewport" content="width=device-width, initial-scale=1.0" />
          <title>DualBridge Profile Isolation Test Page</title>
          <style>
            * { box-sizing: border-box; }
            body {
              margin: 0;
              padding: 8px;
              background: #0E1117;
              color: #E2E8F0;
              font-family: monospace;
              font-size: 11px;
              line-height: 1.4;
            }
            .card {
              background: #151A22;
              border: 1px solid #252E3E;
              border-radius: 8px;
              padding: 8px;
              margin-bottom: 6px;
            }
            .title { color: #4F9CF9; font-weight: bold; margin-bottom: 4px; }
            .row { word-break: break-all; margin: 2px 0; }
            .k { color: #94A3B8; }
            .v { color: #34D399; }
            .empty { color: #64748B; font-style: italic; }
            .btns { display: flex; flex-wrap: wrap; gap: 4px; margin-top: 6px; }
            button {
              background: #1C2330;
              color: #E2E8F0;
              border: 1px solid #334155;
              border-radius: 6px;
              padding: 4px 6px;
              font-size: 10px;
              font-family: monospace;
            }
          </style>
        </head>
        <body>
          <div class="card">
            <div class="title">Local Isolation Test Origin</div>
            <div class="row"><span class="k">Origin:</span> <span id="origin"></span></div>
            <div class="row"><span class="k">Cookie A:</span> <span id="ckA"></span></div>
            <div class="row"><span class="k">Cookie B:</span> <span id="ckB"></span></div>
            <div class="row"><span class="k">LS A:</span> <span id="lsA"></span></div>
            <div class="row"><span class="k">LS B:</span> <span id="lsB"></span></div>
            <div class="row"><span class="k">IDB A:</span> <span id="idbA"></span></div>
            <div class="row"><span class="k">IDB B:</span> <span id="idbB"></span></div>
            <div class="row"><span class="k">IDB Status:</span> <span id="idbStatus">init</span></div>
            <div class="btns">
              <button onclick="window.__iso.refreshView()">Refresh</button>
              <button onclick="window.__iso.setCookie('$COOKIE_KEY_A','$COOKIE_VAL_A')">Set Ck A</button>
              <button onclick="window.__iso.setCookie('$COOKIE_KEY_B','$COOKIE_VAL_B')">Set Ck B</button>
              <button onclick="window.__iso.setLocalStorage('$LS_KEY_A','$LS_VAL_A')">Set LS A</button>
              <button onclick="window.__iso.setLocalStorage('$LS_KEY_B','$LS_VAL_B')">Set LS B</button>
            </div>
          </div>

          <script>
            (function() {
              var idbCache = { a: "", b: "" };
              var idbError = "";
              var idbOpDone = true;
              var idbReadDone = false;

              function readCookie(name) {
                var parts = (document.cookie || "").split(";");
                for (var i = 0; i < parts.length; i++) {
                  var item = parts[i].trim();
                  var eq = item.indexOf("=");
                  if (eq > 0 && item.substring(0, eq) === name) {
                    return decodeURIComponent(item.substring(eq + 1));
                  }
                }
                return "";
              }

              function openDb(onSuccess, onErr) {
                try {
                  var req = indexedDB.open("$IDB_DB_NAME", 1);
                  req.onupgradeneeded = function(ev) {
                    var db = ev.target.result;
                    if (!db.objectStoreNames.contains("$IDB_STORE_NAME")) {
                      db.createObjectStore("$IDB_STORE_NAME");
                    }
                  };
                  req.onsuccess = function(ev) { onSuccess(ev.target.result); };
                  req.onerror = function(ev) {
                    idbError = "IDB open error: " + (ev.target && ev.target.error ? ev.target.error.message : "unknown");
                    onErr(idbError);
                  };
                } catch (e) {
                  idbError = "IDB exception: " + String(e);
                  onErr(idbError);
                }
              }

              function fmt(val) {
                return val ? '<span class="v">' + val + '</span>' : '<span class="empty">(empty)</span>';
              }

              function refreshDom() {
                document.getElementById("origin").textContent = window.location.origin;
                document.getElementById("ckA").innerHTML = fmt(readCookie("$COOKIE_KEY_A"));
                document.getElementById("ckB").innerHTML = fmt(readCookie("$COOKIE_KEY_B"));
                var lA = "";
                var lB = "";
                try { lA = localStorage.getItem("$LS_KEY_A") || ""; } catch (e) {}
                try { lB = localStorage.getItem("$LS_KEY_B") || ""; } catch (e) {}
                document.getElementById("lsA").innerHTML = fmt(lA);
                document.getElementById("lsB").innerHTML = fmt(lB);
                document.getElementById("idbA").innerHTML = fmt(idbCache.a);
                document.getElementById("idbB").innerHTML = fmt(idbCache.b);
                document.getElementById("idbStatus").textContent = idbError || (idbReadDone ? "ready" : "reading...");
              }

              function readIdbAll() {
                idbReadDone = false;
                idbError = "";
                openDb(function(db) {
                  try {
                    var tx = db.transaction("$IDB_STORE_NAME", "readonly");
                    var store = tx.objectStore("$IDB_STORE_NAME");
                    var reqA = store.get("$IDB_KEY_A");
                    var reqB = store.get("$IDB_KEY_B");
                    reqA.onsuccess = function() { idbCache.a = reqA.result || ""; };
                    reqB.onsuccess = function() { idbCache.b = reqB.result || ""; };
                    tx.oncomplete = function() {
                      db.close();
                      idbReadDone = true;
                      refreshDom();
                    };
                    tx.onerror = function() {
                      db.close();
                      idbError = "IDB read tx error";
                      idbReadDone = true;
                      refreshDom();
                    };
                  } catch (e) {
                    db.close();
                    idbError = "IDB read exception: " + String(e);
                    idbReadDone = true;
                    refreshDom();
                  }
                }, function() {
                  idbReadDone = true;
                  refreshDom();
                });
              }

              window.__iso = {
                setCookie: function(name, value) {
                  document.cookie = name + "=" + encodeURIComponent(value) + "; path=/; max-age=86400; SameSite=Lax";
                  refreshDom();
                  return "OK";
                },
                setLocalStorage: function(key, value) {
                  localStorage.setItem(key, value);
                  refreshDom();
                  return "OK";
                },
                writeIdbRecord: function(key, value) {
                  idbOpDone = false;
                  idbError = "";
                  openDb(function(db) {
                    try {
                      var tx = db.transaction("$IDB_STORE_NAME", "readwrite");
                      tx.objectStore("$IDB_STORE_NAME").put(value, key);
                      tx.oncomplete = function() {
                        db.close();
                        idbOpDone = true;
                        readIdbAll();
                      };
                      tx.onerror = function() {
                        db.close();
                        idbError = "IDB write tx error";
                        idbOpDone = true;
                        refreshDom();
                      };
                    } catch (e) {
                      db.close();
                      idbError = "IDB write exception: " + String(e);
                      idbOpDone = true;
                      refreshDom();
                    }
                  }, function() {
                    idbOpDone = true;
                    refreshDom();
                  });
                  return "STARTED";
                },
                triggerIdbRead: function() {
                  readIdbAll();
                  return "STARTED";
                },
                refreshView: function() {
                  readIdbAll();
                  refreshDom();
                },
                readSnapshot: function() {
                  var lA = "";
                  var lB = "";
                  try { lA = localStorage.getItem("$LS_KEY_A") || ""; } catch (e) {}
                  try { lB = localStorage.getItem("$LS_KEY_B") || ""; } catch (e) {}
                  return JSON.stringify({
                    rawCookie: document.cookie || "",
                    cookieA: readCookie("$COOKIE_KEY_A"),
                    cookieB: readCookie("$COOKIE_KEY_B"),
                    lsA: lA,
                    lsB: lB,
                    idbA: idbCache.a || "",
                    idbB: idbCache.b || "",
                    idbError: idbError || "",
                    idbOpDone: idbOpDone,
                    idbReadDone: idbReadDone
                  });
                }
              };

              readIdbAll();
              refreshDom();
            })();
          </script>
        </body>
        </html>
    """.trimIndent()

    fun setCookieJs(name: String, value: String): String =
        "(function(){ return window.__iso ? window.__iso.setCookie(${JSONObject.quote(name)}, ${JSONObject.quote(value)}) : 'NOT_READY'; })();"

    fun setLocalStorageJs(key: String, value: String): String =
        "(function(){ return window.__iso ? window.__iso.setLocalStorage(${JSONObject.quote(key)}, ${JSONObject.quote(value)}) : 'NOT_READY'; })();"

    fun writeIdbJs(key: String, value: String): String =
        "(function(){ return window.__iso ? window.__iso.writeIdbRecord(${JSONObject.quote(key)}, ${JSONObject.quote(value)}) : 'NOT_READY'; })();"

    fun triggerIdbReadJs(): String =
        "(function(){ return window.__iso ? window.__iso.triggerIdbRead() : 'NOT_READY'; })();"

    fun readSnapshotJs(): String =
        "(function(){ return window.__iso ? window.__iso.readSnapshot() : '{\"probeError\":\"Page bridge not ready\"}'; })();"

    fun isReadyJs(): String =
        "(function(){ return window.__iso ? 'READY' : 'WAIT'; })();"
}
