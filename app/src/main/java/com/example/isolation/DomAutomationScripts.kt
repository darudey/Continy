package com.example.isolation

import org.json.JSONObject

/**
 * Real DOM inspection, text injection, and send-button scripts for Gemini, ChatGPT, Claude,
 * and generic chat interfaces. Runs strictly read/write DOM operations inside the user's own
 * WebView session with zero User-Agent spoofing or security bypasses.
 */
object DomAutomationScripts {

    const val MAX_PROBE_RESPONSE_CHARS = 16_000
    const val MAX_PROBE_TAIL_CHARS = 1_000

    fun probeDomJs(): String = """
        (function() {
          try {
            var host = (window.location.host || "").toLowerCase();
            var url = window.location.href || "";

            function isVisible(el) {
              if (!el) return false;
              var style = window.getComputedStyle(el);
              if (!style || style.display === "none" || style.visibility === "hidden" || style.opacity === "0") return false;
              var rect = el.getBoundingClientRect();
              return rect.width > 0 && rect.height > 0;
            }

            function findFirst(selectors) {
              for (var i = 0; i < selectors.length; i++) {
                var nodes = document.querySelectorAll(selectors[i]);
                for (var j = 0; j < nodes.length; j++) {
                  if (isVisible(nodes[j])) {
                    return { el: nodes[j], sel: selectors[i] };
                  }
                }
              }
              return null;
            }

            var inputSelectors = [];
            var sendSelectors = [];
            var stopSelectors = [];
            var responseSelectors = [];

            if (host.indexOf("gemini.google.com") !== -1) {
              inputSelectors = [
                "rich-textarea div.ql-editor[contenteditable='true']",
                "div.ql-editor[contenteditable='true']",
                "div[contenteditable='true'][role='textbox']",
                "textarea"
              ];
              sendSelectors = [
                "button.send-button",
                "button[aria-label*='Send' i]",
                "button[mattooltip*='Send' i]"
              ];
              stopSelectors = [
                "button[aria-label*='Stop' i]",
                "button .stop-icon",
                "mat-icon[fonticon='stop']"
              ];
              responseSelectors = [
                "model-response message-content",
                "model-response .markdown",
                "message-content"
              ];
            } else if (host.indexOf("chatgpt.com") !== -1 || host.indexOf("openai.com") !== -1) {
              inputSelectors = [
                "#prompt-textarea",
                "div[contenteditable='true'][id='prompt-textarea']",
                "textarea[data-id]",
                "div[contenteditable='true'][role='textbox']"
              ];
              sendSelectors = [
                "button[data-testid='send-button']",
                "button[aria-label*='Send' i]"
              ];
              stopSelectors = [
                "button[data-testid='stop-button']",
                "button[aria-label*='Stop' i]"
              ];
              responseSelectors = [
                "[data-message-author-role='assistant'] .markdown",
                "[data-message-author-role='assistant']",
                "article[data-testid*='conversation-turn']"
              ];
            } else if (host.indexOf("claude.ai") !== -1) {
              inputSelectors = [
                "div.ProseMirror[contenteditable='true']",
                "fieldset div[contenteditable='true']",
                "div[contenteditable='true'][role='textbox']"
              ];
              sendSelectors = [
                "button[aria-label*='Send' i]",
                "fieldset button[type='button']"
              ];
              stopSelectors = [
                "button[aria-label*='Stop' i]"
              ];
              responseSelectors = [
                ".font-claude-response",
                ".font-claude-message",
                "[data-test-render-count] .grid-cols-1"
              ];
            } else if (host.indexOf("deepseek.com") !== -1) {
              inputSelectors = [
                "textarea#chat-input",
                "textarea[placeholder*='DeepSeek' i]",
                "textarea[placeholder*='Message' i]",
                "div[contenteditable='true'][role='textbox']",
                "textarea"
              ];
              sendSelectors = [
                "div[role='button'][aria-label*='Send' i]",
                "button[aria-label*='Send' i]",
                "[data-testid*='send' i]",
                "button[type='submit']"
              ];
              stopSelectors = [
                "div[role='button'][aria-label*='Stop' i]",
                "button[aria-label*='Stop' i]",
                "[data-testid*='stop' i]"
              ];
              responseSelectors = [
                ".ds-markdown",
                "[class*='ds-markdown']",
                "[data-message-author-role='assistant']",
                ".markdown"
              ];
            } else if (host.indexOf("perplexity.ai") !== -1) {
              inputSelectors = [
                "textarea[placeholder*='Ask' i]",
                "textarea[placeholder*='Follow' i]",
                "div[contenteditable='true'][role='textbox']",
                "textarea"
              ];
              sendSelectors = [
                "button[aria-label*='Submit' i]",
                "button[aria-label*='Send' i]",
                "button[type='submit']"
              ];
              stopSelectors = [
                "button[aria-label*='Stop' i]"
              ];
              responseSelectors = [
                ".prose",
                "[class*='markdown']",
                "article"
              ];
            } else {
              inputSelectors = [
                "textarea",
                "div[contenteditable='true'][role='textbox']",
                "div[contenteditable='true']",
                "input[type='text']"
              ];
              sendSelectors = [
                "button[type='submit']",
                "button[aria-label*='Send' i]",
                "button[aria-label*='Submit' i]"
              ];
              stopSelectors = [
                "button[aria-label*='Stop' i]"
              ];
              responseSelectors = [
                "article",
                "[role='article']",
                ".markdown"
              ];
            }

            var inputMatch = findFirst(inputSelectors);
            var sendMatch = findFirst(sendSelectors);
            var stopMatch = findFirst(stopSelectors);

            var inputLen = 0;
            if (inputMatch) {
              var el = inputMatch.el;
              var val = (el.tagName === "TEXTAREA" || el.tagName === "INPUT") ? (el.value || "") : (el.innerText || el.textContent || "");
              inputLen = val.trim().length;
            }

            var sendEnabled = false;
            if (sendMatch) {
              var btn = sendMatch.el;
              sendEnabled = !btn.disabled && btn.getAttribute("aria-disabled") !== "true";
            }

            var respNodes = [];
            for (var r = 0; r < responseSelectors.length; r++) {
              var found = document.querySelectorAll(responseSelectors[r]);
              if (found && found.length > 0) {
                for (var k = 0; k < found.length; k++) {
                  var txt = (found[k].innerText || "").trim();
                  if (txt.length > 0) respNodes.push(txt);
                }
                if (respNodes.length > 0) break;
              }
            }

            var latestText = respNodes.length > 0 ? respNodes[respNodes.length - 1] : "";
            var maxProbeChars = $MAX_PROBE_RESPONSE_CHARS;
            var maxTailChars = $MAX_PROBE_TAIL_CHARS;
            var clippedText = latestText.length > maxProbeChars ? latestText.slice(0, maxProbeChars) : latestText;
            var responseTail = latestText.length > maxProbeChars ? latestText.slice(-maxTailChars) : "";
            return JSON.stringify({
              url: url,
              inputDetected: !!inputMatch,
              inputSelectorUsed: inputMatch ? inputMatch.sel : "",
              inputCurrentLength: inputLen,
              sendButtonDetected: !!sendMatch,
              sendButtonEnabled: sendEnabled,
              stopButtonVisible: !!stopMatch,
              messageCount: respNodes.length,
              latestResponseText: clippedText,
              latestResponseTail: responseTail,
              latestResponseLength: latestText.length
            });
          } catch (e) {
            return JSON.stringify({ probeError: String(e) });
          }
        })();
    """.trimIndent()

    fun insertTextJs(text: String): String {
        val quoted = JSONObject.quote(text)
        return """
            (function() {
              try {
                var payload = $quoted;
                function isVisible(el) {
                  if (!el) return false;
                  var s = window.getComputedStyle(el);
                  if (!s || s.display === "none" || s.visibility === "hidden") return false;
                  var r = el.getBoundingClientRect();
                  return r.width > 0 && r.height > 0;
                }
                var selectors = [
                  "rich-textarea div.ql-editor[contenteditable='true']",
                  "#prompt-textarea",
                  "textarea#chat-input",
                  "div.ProseMirror[contenteditable='true']",
                  "textarea[placeholder*='DeepSeek' i]",
                  "textarea[placeholder*='Ask' i]",
                  "div[contenteditable='true'][role='textbox']",
                  "div[contenteditable='true']",
                  "textarea",
                  "input[type='text']"
                ];
                var target = null;
                var usedSel = "";
                for (var i = 0; i < selectors.length; i++) {
                  var list = document.querySelectorAll(selectors[i]);
                  for (var j = 0; j < list.length; j++) {
                    if (isVisible(list[j])) { target = list[j]; usedSel = selectors[i]; break; }
                  }
                  if (target) break;
                }
                if (!target) {
                  return JSON.stringify({ ok: false, detail: "No visible chat input element found" });
                }

                target.focus();
                if (target.tagName === "TEXTAREA" || target.tagName === "INPUT") {
                  var proto = target.tagName === "TEXTAREA" ? window.HTMLTextAreaElement.prototype : window.HTMLInputElement.prototype;
                  var setter = Object.getOwnPropertyDescriptor(proto, "value").set;
                  if (setter) setter.call(target, payload); else target.value = payload;
                  target.dispatchEvent(new Event("input", { bubbles: true }));
                  target.dispatchEvent(new Event("change", { bubbles: true }));
                  var actual = (target.value || "").trim();
                  return JSON.stringify({
                    ok: actual.length > 0,
                    detail: "Inserted " + actual.length + " chars into " + usedSel
                  });
                } else {
                  var sel = window.getSelection();
                  var range = document.createRange();
                  range.selectNodeContents(target);
                  sel.removeAllRanges();
                  sel.addRange(range);
                  var execOk = false;
                  try { execOk = document.execCommand("insertText", false, payload); } catch (e) {}
                  var current = (target.innerText || target.textContent || "").trim();
                  if (!execOk || current.length === 0) {
                    target.textContent = payload;
                    target.dispatchEvent(new InputEvent("input", { bubbles: true, data: payload, inputType: "insertText" }));
                    current = (target.innerText || target.textContent || "").trim();
                  }
                  return JSON.stringify({
                    ok: current.length > 0,
                    detail: "Inserted " + current.length + " chars into " + usedSel + (execOk ? " (execCommand)" : " (DOM fallback)")
                  });
                }
              } catch (e) {
                return JSON.stringify({ ok: false, detail: "Insert exception: " + String(e) });
              }
            })();
        """.trimIndent()
    }

    fun clickSendJs(): String = """
        (function() {
          try {
            function isVisible(el) {
              if (!el) return false;
              var s = window.getComputedStyle(el);
              if (!s || s.display === "none" || s.visibility === "hidden") return false;
              var r = el.getBoundingClientRect();
              return r.width > 0 && r.height > 0;
            }
            var sendSelectors = [
              "button.send-button",
              "button[data-testid='send-button']",
              "[data-testid*='send' i]",
              "button[aria-label*='Send' i]",
              "div[role='button'][aria-label*='Send' i]",
              "button[aria-label*='Submit' i]",
              "button[mattooltip*='Send' i]",
              "button[type='submit']"
            ];
            for (var i = 0; i < sendSelectors.length; i++) {
              var nodes = document.querySelectorAll(sendSelectors[i]);
              for (var j = 0; j < nodes.length; j++) {
                var btn = nodes[j];
                if (isVisible(btn) && !btn.disabled && btn.getAttribute("aria-disabled") !== "true") {
                  btn.click();
                  return JSON.stringify({ ok: true, detail: "Clicked send button (" + sendSelectors[i] + ")" });
                }
              }
            }
            // Controlled Enter-key fallback on focused composer (handles DeepSeek & custom composers)
            var active = document.activeElement;
            if (active && (active.tagName === "TEXTAREA" || active.isContentEditable)) {
              var evInit = { key: "Enter", code: "Enter", keyCode: 13, which: 13, shiftKey: false, bubbles: true, cancelable: true };
              active.dispatchEvent(new KeyboardEvent("keydown", evInit));
              active.dispatchEvent(new KeyboardEvent("keypress", evInit));
              active.dispatchEvent(new KeyboardEvent("keyup", evInit));
              return JSON.stringify({ ok: true, detail: "Dispatched Enter key on focused chat input" });
            }
            return JSON.stringify({ ok: false, detail: "No enabled Send button found" });
          } catch (e) {
            return JSON.stringify({ ok: false, detail: "Send exception: " + String(e) });
          }
        })();
    """.trimIndent()
}
