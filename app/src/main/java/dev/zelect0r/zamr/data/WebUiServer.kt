package dev.zelect0r.zamr.data

import android.util.Log
import fi.iki.elonen.NanoHTTPD
import java.io.File
import java.net.ServerSocket

/**
 * Serves the WebUIs of installed modules. Each module is exposed under
 * `http://127.0.0.1:<port>/<module-id>/...` – the path points to the
 * module's `webroot` directory.
 */
private const val TAG = "ZAMR-WebUI"

/**
 * Bootstrap that exposes the native root-exec bridge to any WebUI page:
 * defines `window.ksu` / `window.kernelsu` (full KernelSU WebUI facade incl.
 * io/pm/moduleInfo/spawn/toast), `window.magisk` / `window.apatch` /
 * `window.mmrl` (exec facade) dispatching to `window.__zamr.exec1` (sync) or
 * `exec3` (async, KernelSU style) depending on the argument count (2-arg
 * callback style is treated as `exec(cmd, callback)`).
 */
/** Matches `crossorigin` inside link/script tags so it can be stripped. */
internal val CROSSORIGIN_TAG_REGEX = Regex("""(<(?:link|script)\b[^>]*?)\s+crossorigin""")

internal const val BRIDGE_SHIM = """

<script>
(function () {
  try {
    var hasZamr = typeof window.__zamr === "object" && window.__zamr !== null;

    // Opaque canvas fallback: the WebView is transparent, so pages that do
    // not paint their own background would let the dark Compose surface show
    // through. Provide System Canvas/CanvasText defaults (W3C css-color-4)
    // before any module styles load; explicit page styles win later.
    try {
      var __canvasStyle = document.createElement("style");
      __canvasStyle.id = "__zr_canvas";
      __canvasStyle.textContent =
        ":root{color-scheme:light}" +
        "html{background-color:Canvas;color:CanvasText}" +
        "body{background-color:Canvas}";
      (document.head || document.documentElement).appendChild(__canvasStyle);
      // If the page still ends up transparent after layout, tint the root
      // element to a light color (only in that fallback case). KernelSU/APatch
      // webUIs are designed for a light manager background, so forcing dark here
      // would render dark text on dark surfaces (blank/empty screen).
      setTimeout(function () {
        try {
          var __bodyBg = getComputedStyle(document.body).backgroundColor;
          if (!__bodyBg || __bodyBg === "transparent" || __bodyBg === "rgba(0, 0, 0, 0)") {
            document.documentElement.style.backgroundColor = "#fef7ff";
            document.documentElement.style.color = "#1a1c20";
          }
        } catch (e) {}
      }, 0);
    } catch (e) {
      console.warn("[ZAMR] canvas fallback error: " + e.message);
    }

    // Neutralize `crossorigin` on link elements: Vite's runtime preload
    // helper inserts it, which makes Chromium load the CSS in CORS mode and
    // fail the preload (console: "Unable to preload CSS"). Since we serve
    // everything same-origin, we can safely drop the attribute.
    try {
      var __origLinkSetAttr = HTMLLinkElement.prototype.setAttribute;
      HTMLLinkElement.prototype.setAttribute = function (n, v) {
        if (String(n).toLowerCase() === "crossorigin") {
          console.info("[ZAMR] dropped crossorigin on <link>");
          return;
        }
        return __origLinkSetAttr.call(this, n, v);
      };
      Object.defineProperty(HTMLLinkElement.prototype, "crossOrigin", {
        configurable: true,
        get: function () { return null; },
        set: function () { /* ignore */ }
      });
    } catch (e) {
      console.warn("[ZAMR] crossorigin patch error: " + e.message);
    }

    // Vite also creates preload links at runtime via document.createElement("link")
    // followed by rel = "preload". Turn those into plain stylesheets right away
    // so Chromium never enters the CORS preload path (and never logs
    // "Unable to preload CSS").
    try {
      var __origCreateElement = document.createElement.bind(document);
      document.createElement = function (tag, options) {
        var el = __origCreateElement(tag, options);
        if (String(tag).toLowerCase() === "link") {
          var __linkSetAttr = el.setAttribute.bind(el);
          Object.defineProperty(el, "setAttribute", {
            configurable: true,
            value: function (n, v) {
              if (String(n).toLowerCase() === "crossorigin") {
                console.info("[ZAMR] dropped crossorigin on <link>");
                return;
              }
              return __linkSetAttr(n, v);
            }
          });
          var __linkRel = "";
          Object.defineProperty(el, "rel", {
            configurable: true,
            get: function () { return __linkRel; },
            set: function (v) {
              if (String(v).toLowerCase() === "preload") {
                console.info("[ZAMR] forced rel=stylesheet on <link>");
                __linkRel = "stylesheet";
              } else {
                __linkRel = String(v);
              }
            }
          });
        }
        return el;
      };
    } catch (e) {
      console.warn("[ZAMR] createElement patch error: " + e.message);
    }

    window.__zrExec = function () {
      var a = arguments;
      var __callCb = function (cb, code, out, err) {
        try { if (cb && typeof window[cb] === "function") window[cb](code, out, err); } catch (e) {}
      };
      var __callAsync = function (z) {
        try { z.exec3(String(a[0]), String(a[1] || "{}"), __zrNormalizeCb(a.length >= 3 ? a[2] : a[1])); }
        catch (e) { __callCb(a.length >= 3 ? a[2] : a[1], -1, "", String(e)); }
      };
      // Probe lazily: the JavascriptInterface may only be bound once
      // navigation commits, so never snapshot it at parse time.
      var zamr = window.__zamr;
      if (zamr && typeof zamr.exec3 === "function") return __callAsync(zamr);
      // Bridge not bound yet: wait up to ~1s, then fail loudly instead of
      // leaving the page's promise pending forever (permanent skeleton).
      var tries = 0;
      var timer = setInterval(function () {
        tries++;
        var z = window.__zamr;
        if (z && typeof z.exec3 === "function") { clearInterval(timer); __callAsync(z); return; }
        if (tries >= 20) {
          clearInterval(timer);
          var cb = a.length >= 3 ? a[2] : a[1];
          __callCb(cb, -1, "", "[ZAMR] __zamr bridge unavailable");
        }
      }, 50);
      return "";
    };
    var __zrShell = function (cmd) {
      try { return window.__zamr.exec1(String(cmd)) || ""; } catch (e) { return ""; }
    };
    var __zrSh = function (cmd) { return __zrShell(cmd).trim(); };
    var __zrQ = function (s) { return String(s).replace(/'/g, "'\\''"); };
    // The native bridge only knows global callback names, but APatch allows
    // passing anonymous functions directly. Register such functions under a
    // unique global name (removed after first invocation) so both work.
    var __zrCbSeq = 0;
    var __zrNormalizeCb = function (cb) {
      if (typeof cb === "function") {
        var nm = "__zrCb_" + (++__zrCbSeq) + "_" + Date.now();
        window[nm] = function () {
          try { delete window[nm]; } catch (e) {}
          return cb.apply(null, arguments);
        };
        return nm;
      }
      return cb;
    };
    var __zrTest = function (flag, p) {
      return __zrSh("test " + flag + " '" + __zrQ(p) + "' && echo 1 || echo 0") === "1";
    };
    var __zrInstall = function (name, obj) {
      var cur = window[name];
      if (!cur || typeof cur.exec !== "function") {
        window[name] = obj;
      }
    };
    // Minimal EventEmitter compatible with the KernelSU/APatch spawn protocol:
    // the page registers listeners on the object stored at window[cb] (and its
    // .stdout / .stderr sub-emitters) before spawn() returns.
    var __zrEmitter = function (base) {
      base = (base && typeof base === "object") ? base : {};
      if (typeof base.on === "function") return base;
      var ls = {};
      base._listeners = ls;
      base.on = function (ev, fn) {
        (ls[ev] = ls[ev] || []).push(fn);
        return base;
      };
      base.once = function (ev, fn) {
        var w = function () { base.removeListener(ev, w); fn.apply(null, arguments); };
        return base.on(ev, w);
      };
      base.removeListener = function (ev, fn) {
        if (ls[ev]) ls[ev] = ls[ev].filter(function (f) { return f !== fn; });
        return base;
      };
      base.removeAllListeners = function (ev) {
        if (ev) delete ls[ev]; else ls = base._listeners = {};
        return base;
      };
      base.listeners = function (ev) { return (ls[ev] || []).slice(); };
      base.listenerCount = function (ev) { return (ls[ev] || []).length; };
      base.emit = function (ev) {
        var args = Array.prototype.slice.call(arguments, 1);
        var arr = (ls[ev] || []).slice();
        for (var i = 0; i < arr.length; i++) { try { arr[i].apply(null, args); } catch (e) {} }
        return arr.length > 0;
      };
      return base;
    };
    var __zrBaseFacade = { exec: window.__zrExec };
    var __zrKsuFacade = (function () {
      var fileStat = function (p, flag) {
        return __zrSh("stat -c '" + flag + "' '" + __zrQ(p) + "' 2>/dev/null");
      };
      var fileObj = function (path) {
        var p = String(path);
        return {
          exists: function () { return __zrTest("-e", p); },
          isFile: function () { return __zrTest("-f", p); },
          isDirectory: function () { return __zrTest("-d", p); },
          canRead: function () { return __zrTest("-r", p); },
          canWrite: function () { return __zrTest("-w", p); },
          canExecute: function () { return __zrTest("-x", p); },
          createNewFile: function () { __zrSh("touch '" + __zrQ(p) + "'"); return true; },
          delete: function () { __zrSh("rm -f '" + __zrQ(p) + "'"); return true; },
          deleteRecursive: function () { __zrSh("rm -rf '" + __zrQ(p) + "'"); return true; },
          mkdir: function () { __zrSh("mkdir '" + __zrQ(p) + "'"); return true; },
          mkdirs: function () { __zrSh("mkdir -p '" + __zrQ(p) + "'"); return true; },
          renameTo: function (n) { __zrSh("mv '" + __zrQ(p) + "' '" + __zrQ(n) + "'"); return true; },
          list: function () {
            try {
              return JSON.stringify(__zrSh("ls -A '" + __zrQ(p) + "'").split("\n").filter(function (s) { return s.length > 0; }));
            } catch (e) { return "[]"; }
          },
          listFiles: function () { return this.list(); },
          length: function () { return parseInt(fileStat(p, "%s"), 10) || 0; },
          lastModified: function () { return parseInt(fileStat(p, "%Y"), 10) * 1000 || 0; },
          setLastModified: function (t) { __zrSh("touch -d @" + Math.floor(t / 1000) + " '" + __zrQ(p) + "'"); return true; },
          getAbsolutePath: function () { return fileStat(p, "%n") || p; },
          getCanonicalPath: function () { var r = __zrSh("readlink -f '" + __zrQ(p) + "'"); return r || p; },
          getParent: function () { return __zrSh("dirname '" + __zrQ(p) + "'"); },
          getPath: function () { return p; },
          getName: function () { return __zrSh("basename '" + __zrQ(p) + "'"); },
          isHidden: function () { var n = this.getName(); return n.length > 0 && n.charAt(0) === "."; },
          isBlock: function () { return __zrTest("-b", p); },
          isCharacter: function () { return __zrTest("-c", p); },
          isSymlink: function () { return __zrTest("-L", p); },
          createNewSymlink: function (target) { __zrSh("ln -s '" + __zrQ(target) + "' '" + __zrQ(p) + "'"); return true; },
          createNewLink: function (target) { __zrSh("ln '" + __zrQ(target) + "' '" + __zrQ(p) + "'"); return true; },
          clear: function () { __zrSh(": > '" + __zrQ(p) + "'"); return true; },
          setReadOnly: function () { __zrSh("chmod 444 '" + __zrQ(p) + "'"); return true; },
          setReadable: function (flag) { __zrSh("chmod " + (flag ? "u+r" : "u-r") + " '" + __zrQ(p) + "'"); return true; },
          setWritable: function (flag) { __zrSh("chmod " + (flag ? "u+w" : "u-w") + " '" + __zrQ(p) + "'"); return true; },
          setExecutable: function (flag) { __zrSh("chmod " + (flag ? "u+x" : "u-x") + " '" + __zrQ(p) + "'"); return true; },
          getFreeSpace: function () { return 0; },
          getTotalSpace: function () { return 0; },
          getUsableSpace: function () { return 0; },
          newInputStream: function () { return null; },
          newOutputStream: function () { return null; },
          toString: function () { return p; }
        };
      };
      var PM_FLAG = /^-(?:s|3|d|e|u|i|f|a)$/;
      var pmList = function (args) {
        // Accept an array of arguments (KernelSU style), a whitespace
        // separated string, or a bare filter string. Supported flags are
        // passed through to `pm list packages` (e.g. -s system, -3
        // third-party, -d disabled, -e enabled); "user"/"system" are mapped
        // to their -3/-s equivalents; anything else becomes the substring
        // filter.
        var tokens = [];
        if (typeof args === "string") {
          tokens = args.trim().split(/\s+/);
        } else if (Array.isArray(args)) {
          tokens = args.map(String);
        }
        var flags = [];
        var filter = "";
        for (var i = 0; i < tokens.length; i++) {
          var t = tokens[i];
          if (!t) continue;
          if (PM_FLAG.test(t)) flags.push(t);
          else if (t === "user" || t === "system") flags.push(t === "user" ? "-3" : "-s");
          else if (t === "all") { /* no flag */ }
          else if (!filter) filter = t;
        }
        var out = __zrSh("pm list packages " + flags.join(" ") + (filter ? " " + __zrQ(filter) : "") + " 2>/dev/null");
        var arr = out.split("\n").map(function (l) { return l.replace(/^package:/, "").trim(); }).filter(function (s) { return s.length > 0; });
        if (filter) {
          var f = filter.toLowerCase();
          arr = arr.filter(function (s) { return s.toLowerCase().indexOf(f) !== -1; });
        }
        try { return JSON.stringify(arr); } catch (e) { return "[]"; }
      };
      var pkgInfo = function (pkg) {
        var info = { packageName: pkg, name: pkg, appLabel: pkg, isSystem: null, uid: null, userId: null, versionName: "", versionCode: 0 };
        var d = __zrSh("dumpsys package '" + __zrQ(pkg) + "' 2>/dev/null | grep -E \"versionName=|versionCode=|userId=|firstInstallTime=|lastUpdateTime=|flags=\" | head -16");
        d.split("\n").forEach(function (l) {
          var eq = l.indexOf("=");
          if (eq <= 0) return;
          var k = l.substring(0, eq).trim();
          var v = l.substring(eq + 1).trim();
          if (k === "versionName") info.versionName = v;
          else if (k === "versionCode") { var vc = parseInt(v, 10); if (!isNaN(vc)) info.versionCode = vc; }
          else if (k === "userId") { var u = parseInt(v, 10); if (!isNaN(u)) { info.uid = u; info.userId = Math.floor(u / 100000); } }
          else if (k === "firstInstallTime") info.firstInstallTime = v;
          else if (k === "lastUpdateTime") info.lastUpdateTime = v;
          else if (k === "flags") {
            if (v.indexOf("FLAG_SYSTEM") !== -1) info.isSystem = true;
            else {
              var m = v.match(/0x[0-9a-f]+/);
              info.isSystem = m ? ((parseInt(m[0], 16) & 1) === 1) : false;
            }
          }
        });
        if (!info.versionName && info.uid === null) info.error = "Package not found or inaccessible";
        return info;
      };
      var pkgInfoList = function (list) {
        var names = [];
        try { names = (typeof list === "string") ? JSON.parse(list) : list; } catch (e) { names = []; }
        if (!Array.isArray(names)) names = [names];
        var MAX = 50;
        if (names.length > MAX) {
          console.warn("[ZAMR] getPackagesInfo capped at " + MAX + " packages");
          names = names.slice(0, MAX);
        }
        var out = [];
        for (var i = 0; i < names.length; i++) {
          var n = names[i];
          var pkg = String(n && typeof n === "object" && n.name ? n.name : n);
          if (pkg) out.push(pkgInfo(pkg));
        }
        try { return JSON.stringify(out); } catch (e) { return "[]"; }
      };
      return {
        exec: window.__zrExec,
        toast: function (m) { try { window.__zamr.toast(String(m)); } catch (e) {} },
        fullScreen: function () { console.info("[ZAMR] fullScreen no-op"); },
        enableEdgeToEdge: function () {},
        exit: function () { console.info("[ZAMR] ksu.exit no-op"); },
        moduleInfo: function (id) {
          var p = id ? "/data/adb/modules/" + String(id) + "/module.prop" : "/data/adb/modules/*/module.prop";
          var out = __zrSh("cat " + p + " 2>/dev/null");
          var obj = {};
          out.split("\n").forEach(function (l) {
            var i = l.indexOf("=");
            if (i > 0) obj[l.substring(0, i).trim()] = l.substring(i + 1).trim();
          });
          try { return JSON.stringify(obj); } catch (e) { return "{}"; }
        },
        listPackages: function (args) { return pmList(args); },
        getPackagesInfo: function (list) { return pkgInfoList(list); },
        pm: function () {
          var that = this;
          return { version: function () { return "0"; }, listPackages: function (args) { return pmList(args); }, getPackagesInfo: function (list) { return that.getPackagesInfo(list); } };
        },
        spawn: function (cmd, args, options, cb) {
          var c = String(cmd);
          // APatch passes arguments as a JSON-array string; KernelSU passes a
          // real array. Accept both.
          var argArr = args;
          if (typeof argArr === "string") {
            try { argArr = JSON.parse(argArr); } catch (e) { argArr = null; }
          }
          if (argArr && Array.isArray(argArr)) {
            for (var i = 0; i < argArr.length; i++) c += " '" + __zrQ(argArr[i]) + "'";
          }
          var origFn = (typeof cb === "function") ? cb : null;
          var cbName = __zrNormalizeCb(cb);
          // Resolve (or create) the emitter object under window[cbName] and
          // make sure the stdout/stderr sub-emitters exist, like
          // KernelSU/APatch.
          var emitter = __zrEmitter(window[cbName]);
          if (!emitter.stdout || typeof emitter.stdout.on !== "function") emitter.stdout = __zrEmitter();
          if (!emitter.stderr || typeof emitter.stderr.on !== "function") emitter.stderr = __zrEmitter();
          window[cbName] = emitter;
          var ourCb = "__zrSpawnCb_" + Date.now() + "_" + Math.floor(Math.random() * 1e6);
          window[ourCb] = function (code, out, err) {
            try { delete window[ourCb]; } catch (e) {}
            var o = String(out || "").split("\n");
            for (var k = 0; k < o.length; k++) { if (o[k]) { try { emitter.stdout.emit("data", o[k]); } catch (e) {} } }
            var er = String(err || "").split("\n");
            for (var j = 0; j < er.length; j++) { if (er[j]) { try { emitter.stderr.emit("data", er[j]); } catch (e) {} } }
            try { emitter.emit("exit", code); } catch (e) {}
            // If the page passed an anonymous callback (not an emitter name),
            // also deliver the standard exec-style completion tuple to it.
            if (origFn) { try { origFn(code, out, err); } catch (e) {} }
            if (code !== 0) {
              try {
                var errObj = new Error(er.join("\n") || ("exit code " + code));
                errObj.exitCode = code;
                emitter.emit("error", errObj);
              } catch (e) {}
            }
          };
          window.__zamr.exec3(c, options ? String(options) : "{}", ourCb);
          return emitter;
        },
        io: function () {
          return {
            version: function () { return "0"; },
            File: fileObj,
            FileInputStream: function () { return { open: function () {}, read: function () { return ""; }, available: function () { return 0; }, close: function () {} }; },
            FileOutputStream: function () { return { open: function () {}, write: function () {}, flush: function () {}, close: function () {} }; },
            RandomAccessFile: function () { return { open: function () {}, read: function () { return ""; }, write: function () {}, close: function () {} }; }
          };
        }
      };
    })();
    __zrInstall("ksu", __zrKsuFacade);
    __zrInstall("kernelsu", __zrKsuFacade);
    __zrInstall("magisk", __zrBaseFacade);
    __zrInstall("apatch", __zrBaseFacade);
    __zrInstall("mmrl", __zrBaseFacade);
    // Some pages swap window.ksu = window.apatch when apatch.ksu is
    // undefined. Mark our own apatch facade as KernelSU-compatible so the
    // full facade (io/pm/toast/...) stays in place.
    try {
      if (window.apatch && window.apatch.exec === window.__zrExec) {
        Object.defineProperty(window.apatch, "ksu", { value: true, configurable: true });
      }
    } catch (e) {}
    var isIntegrity = false;
    try { isIntegrity = location.pathname.indexOf("/playintegrityfix/") === 0; } catch (e) {}
    // Hide small top navigation bars (back chevron etc.) in every WebUI.
    try {
      var st = document.createElement("style");
      // Only hide floating back-chevron chrome injected by module templates.
      // Do NOT hide .home-topbar/.top-bar/.header/.toolbar: modules like
      // Integrity Box and Hybrid Mount use those classes for real content
      // and interactive controls (reset/expand buttons).
      st.textContent = "#iframe-back-btn,.iframe-back-btn{display:none !important}";
      (document.head || document.documentElement).appendChild(st);
      console.info("[ZAMR] hidden #iframe-back-btn");
    } catch (e) {
      console.warn("[ZAMR] hide-topbar error: " + e.message);
    }
    var __zrHideTopFixed = function () {
      try {
        var els = document.querySelectorAll("body *");
        for (var i = 0; i < els.length; i++) {
          var el = els[i];
          // Never hide elements inside #app: those belong to the module UI
          // (e.g. small fixed badges/chips) and are content, not chrome.
          var anc = el, inApp = false;
          while (anc && anc !== document.body) {
            if (anc.id === "app") { inApp = true; break; }
            anc = anc.parentNode;
          }
          if (inApp) continue;
          var cs = getComputedStyle(el);
          // Only tiny floating chrome (e.g. back chevrons), never content
          // sections: sticky headers/search bars belong to the module UI.
          if (cs.position === "fixed" && parseFloat(cs.height) <= 56 && parseFloat(cs.top) < 80) {
            var label = el.tagName.toLowerCase() + "." + String(el.className || "").replace(/\s+/g, ".");
            console.info("[ZAMR] topfixed <" + label + "> h=" + cs.height + " t=" + cs.top + " z=" + cs.zIndex);
            el.style.display = "none";
            el.setAttribute("data-zamr-hidden", "1");
            console.info("[ZAMR] hid fixed top element <" + label + ">");
          }
        }
      } catch (e2) {
        console.warn("[ZAMR] topfixed error: " + e2.message);
      }
    };
    try {
      setTimeout(__zrHideTopFixed, 1200);
      setTimeout(__zrHideTopFixed, 4000);
    } catch (e) {
      console.warn("[ZAMR] topfixed scan error: " + e.message);
    }
    // Convert `link[rel="preload"][as="style"]` into plain stylesheets so
    // Chromium never subjects them to CORS rules (Vite lazy chunk CSS).
    try {
      var fixPreloadStyles = function (root) {
        var links = (root || document).querySelectorAll('link[rel="preload"][as="style"]');
        for (var i = 0; i < links.length; i++) {
          var l = links[i];
          if (l.getAttribute("data-zamr-fixed") === "1") continue;
          l.setAttribute("rel", "stylesheet");
          l.removeAttribute("crossorigin");
          l.setAttribute("data-zamr-fixed", "1");
          console.info("[ZAMR] converted preload->stylesheet " + l.href);
        }
      };
      fixPreloadStyles(document);
      new MutationObserver(function () {
        try { fixPreloadStyles(document); } catch (e) {}
      }).observe(document, { subtree: true, childList: true });
    } catch (e) {
      console.warn("[ZAMR] preload fix error: " + e.message);
    }
    setTimeout(function () {
      try {
        var appEl = document.querySelector("#app");
        if (appEl && appEl.children.length === 0) {
          console.info("[ZAMR] probe: #app empty after 5s");
        }
      } catch (e) {}
    }, 5000);
    window.onerror = function (msg, src, line, col) {
      console.error("[ZAMR] onerror: " + msg + " @" + line + ":" + col + " (" + src + ")");
      return false;
    };
    window.addEventListener("unhandledrejection", function (e) {
      var r = e.reason;
      console.error("[ZAMR] unhandledrejection: " + ((r && r.message) ? r.message : String(r)));
    });
    window.__zrForceVisible = function () {
      try {
        var html = document.documentElement;
        if (!html) return;
        var ih = window.innerHeight || 0;
        if (html.classList.contains("i18n-pending")) {
          html.classList.remove("i18n-pending");
          var savedLang = "?";
          try { savedLang = localStorage.getItem("ibLang"); } catch (ignored) {}
          console.info("[ZAMR] forced clear i18n-pending; ibLang=" + savedLang);
        }
        var app = document.querySelector(".app");
        if (app) {
          var vis = getComputedStyle(app).visibility;
          if (vis === "hidden") {
            app.style.visibility = "visible";
            console.info("[ZAMR] forced .app visible");
          }
          if (isIntegrity && ih > 0) {
            app.style.setProperty("height", ih + "px", "important");
            app.style.setProperty("minHeight", ih + "px", "important");
            console.info("[ZAMR] forced .app height=" + ih + "px now=" + getComputedStyle(app).height);
          }
        }
        // Generic fix: some pages declare #app height:100% but inherit a
        // 0-height body, leaving the whole UI collapsed to 0px.
        var appEl = document.getElementById("app");
        if (appEl && ih > 0 && appEl.clientHeight === 0) {
          var curH = parseFloat(getComputedStyle(appEl).height);
          if (!curH || curH < 200) {
            if (!html.classList.contains("md3-active")) {
              appEl.style.setProperty("height", ih + "px", "important");
              appEl.style.setProperty("minHeight", ih + "px", "important");
              console.info("[ZAMR] forced #app height=" + ih + "px (was " + curH + ")");
            } else {
              // md3 pages (e.g. Hybrid Mount) must keep natural height so the
              // document can grow and scroll; forcing viewport height locks it.
              appEl.style.setProperty("height", "auto", "important");
              appEl.style.setProperty("minHeight", "100%", "important");
              console.info("[ZAMR] md3 #app left auto (force skipped)");
            }
            appEl.style.overflowY = "auto";
          }
        }
        var intro = document.getElementById("intro-overlay");
        if (intro && !intro.classList.contains("hidden")) {
          intro.classList.add("hidden");
          console.info("[ZAMR] hid #intro-overlay");
        }
      } catch (err) {
        console.warn("[ZAMR] forceVisible error: " + err.message);
      }
    };
    function __zrArmForceVisible() {
      setTimeout(window.__zrForceVisible, 1200);
    }
    if (document.readyState === "loading") {
      document.addEventListener("DOMContentLoaded", __zrArmForceVisible);
    } else {
      __zrArmForceVisible();
    }
    function __zrReportLayout() {
      try {
        var d = document.documentElement;
        var b = document.body;
        var app = document.getElementById("app");
        var appStyle = app ? getComputedStyle(app) : null;
        var cssr = 0, st;
        if (document.styleSheets) {
          for (var i = 0; i < document.styleSheets.length; i++) {
            st = document.styleSheets[i];
            if (st.ownerNode && st.ownerNode.getAttribute && st.ownerNode.getAttribute("cssr-id")) cssr++;
          }
        }
        var vApp = document.querySelectorAll("[data-v-app]").length;
        var sheets = document.styleSheets ? document.styleSheets.length : -1;
        var links = document.querySelectorAll("link[rel=stylesheet]").length;
        var panActive = document.querySelectorAll(".tab-panel.active").length;
        var panels = document.querySelectorAll(".tab-panel").length;
        var navBtns = document.querySelectorAll(".bottom-nav button, .bottom-nav [role=tab], .nav button, .tabs button, header button, .top-nav button").length;
        var pending = document.querySelectorAll(".i18n-pending").length;
        if (!window.__zrClicks) {
          window.__zrClicks = 0;
          document.addEventListener("click", function () { window.__zrClicks++; }, true);
        }
        var kids = []; var seen = 0;
        var walkKids = function (el, limit) {
          if (seen >= limit) return;
          var children = el ? el.children : [];
          if (!children || !children.length) return;
          for (var i = 0; i < children.length && seen < limit; i++) {
            var c = children[i]; var cs = getComputedStyle(c);
            kids.push((c.className || c.tagName) + ":" + cs.display + ":" + c.clientHeight + ":" + cs.opacity);
            seen++; walkKids(c, limit);
          }
        };
        walkKids(document.getElementById("app"), 12);
        try {
          var tb = document.querySelector('.top-bar');
          if (tb) {
            var tbcs = getComputedStyle(tb);
            var tbkid = tb.firstElementChild;
            var tbc = tbkid ? getComputedStyle(tbkid).color : '';
            var tbtxt = tbkid ? (tbkid.textContent || '').replace(/\s+/g, ' ').slice(0, 16) : '';
            console.log('[ZAMR] topbar bg=' + tbcs.backgroundColor + ' h=' + tb.clientHeight + ' o=' + tbcs.opacity + ' kid=' + (tbkid ? tbkid.className : '-') + ' c=' + tbc + ' txt=[' + tbtxt + ']');
          }
        } catch (e) {}
        console.log("[ZAMR] layout docH=" + (d ? d.scrollHeight : -1)
          + " bodyH=" + (b ? b.scrollHeight : -1)
          + " app#=" + (app ? app.children.length : -1)
          + " appInner=" + (app ? Math.max(0, app.innerHTML.length) : -1)
          + " cssr=" + cssr
          + " dataVApp=" + vApp
          + " appStyle=" + (appStyle ? (appStyle.height + "/" + appStyle.display) : "none")
          + " htmlClass=" + (d ? d.className : "?")
          + " sheets=" + sheets + " links=" + links + " panActive=" + panActive
          + " panels=" + panels + " navBtns=" + navBtns + " clicks=" + (window.__zrClicks || 0) + " i18nPending=" + pending + " kids=" + kids.join("|"));
      } catch (err) {
        console.warn("[ZAMR] layout error: " + err.message);
      }
    }
    setTimeout(__zrReportLayout, 2500);
    for (var __zrI = 0; __zrI < 5; __zrI++) {
      (function (i) {
        setTimeout(function () { __zrReportLayout(); }, 4000 + i * 2000);
      })(__zrI);
    }
    console.info("[ZAMR] shim ready; __zamr=" + hasZamr + "; ksu.exec=" + (typeof window.ksu.exec));
  } catch (e) {
    console.warn("[ZAMR] shim error: " + e.message);
  }
})();
</script>
"""

class WebUiServer : NanoHTTPD("127.0.0.1", 0) {

    /** Module ID → webroot directory. */
    private val roots = HashMap<String, File>()

    /** Last module whose WebUI was opened; used as fallback root for pages
     *  that request absolute paths like /assets/... (KernelSU convention). */
    @Volatile
    private var lastRegistered: String? = null

    /** User-selected root manager ("magisk"/"kernelsu"/"apatch"/null = auto). */
    @Volatile
    var bridgeManager: String? = null
        private set

    fun setBridgeManager(manager: String?) {
        bridgeManager = manager?.takeIf { it.isNotBlank() }
    }

    val isRunning get() = wasStarted()

    fun register(moduleId: String, webroot: File) {
        roots[moduleId] = webroot
        lastRegistered = moduleId
    }

    fun unregister(moduleId: String) {
        roots.remove(moduleId)
        if (lastRegistered == moduleId) lastRegistered = null
    }

    /** Starts on a free port if not already started. Returns false on error. */
    fun ensureStarted(): Boolean {
        return try {
            if (!isRunning) start(SOCKET_READ_TIMEOUT, false)
            true
        } catch (_: Exception) {
            false
        }
    }

    override fun serve(session: IHTTPSession): Response {
        // Only plain reads are served; anything else (POST/PUT/DELETE)
        // is rejected before touching the filesystem.
        if (session.method != Method.GET && session.method != Method.HEAD) {
            Log.w(TAG, "WebUI ${session.method} ${session.uri} rejected (GET/HEAD only)")
            return respond(session, session.uri, "method not allowed",
                newFixedLengthResponse(Response.Status.METHOD_NOT_ALLOWED, MIME_PLAINTEXT, "method not allowed"))
        }
        val uri = session.uri.trimStart('/')
        val slash = uri.indexOf('/')
        val moduleId = if (slash > 0) uri.substring(0, slash) else null
        val relPath = if (slash > 0) uri.substring(slash + 1).ifEmpty { "index.html" } else uri
        var root = moduleId?.let { roots[it] }
        var file = root?.let { resolveSafely(it, relPath) }
        if (root == null || file == null) {
            // Fallback: some KernelSU WebUIs request absolute paths like
            // /assets/... or /ksu-webui.css without the module id; resolve
            // against the last opened module's webroot.
            val fb = lastRegistered?.let { roots[it] }
            if (fb != null) {
                val f = resolveSafely(fb, uri)?.takeIf { it.isFile }
                    ?: resolveSafely(fb, relPath)?.takeIf { it.isFile }
                if (f != null) {
                    root = fb
                    file = f
                    Log.i(TAG, "fallback: '$uri' resolved under '${fb.path}'")
                }
            }
        }
        if (root == null) {
            Log.w(TAG, "WebUI 404: unknown module '$uri' (registered keys: ${roots.keys})")
            return respond(session, uri, "module unknown",
                newFixedLengthResponse(Response.Status.NOT_FOUND, MIME_PLAINTEXT, "module unknown"))
        }
        if (file == null) {
            Log.w(TAG, "WebUI 404: '$relPath' not found under '${root.path}' (uri=$uri)")
            return respond(session, uri, "file not found",
                newFixedLengthResponse(Response.Status.NOT_FOUND, MIME_PLAINTEXT, "file not found"))
        }
        val mime = mimeFor(file.name)
        val rootForCss = root
        return respond(
            session, uri, "$mime ${file.length()}B",
            serveFile(file, moduleId ?: lastRegistered, cssPreloadLinks(rootForCss, moduleId ?: lastRegistered)),
        )
    }

    /** Vite's runtime chunk loader checks whether a CSS URL already exists as
     *  a stylesheet <link>; if it does, it skips its fragile preload promise
     *  entirely (which otherwise rejects with "Unable to preload CSS"). We
     *  pre-declare every .css file of the module so that path never runs. */
    private fun cssPreloadLinks(root: File?, moduleId: String?): String {
        if (root == null || moduleId == null) return ""
        return try {
            val sb = StringBuilder()
            root.walkTopDown()
                .filter { it.isFile && it.extension.equals("css", ignoreCase = true) }
                .sortedBy { it.path }
                .forEach { f ->
                    val rel = f.relativeTo(root).path.replace('\\', '/')
                    sb.append("<link rel=\"stylesheet\" href=\"/$moduleId/$rel\">")
                }
            sb.toString()
        } catch (_: Exception) {
            ""
        }
    }

    private fun serveFile(file: File, moduleId: String?, cssLinks: String): Response {
        val mime = mimeFor(file.name)
        return if (mime.startsWith("text/html")) {
            // Serve HTML verbatim, like APatch/KernelSU's SuFilePathHandler:
            // no shim, no meta injection, no CSS pre-declaration. The page
            // talks to the native KsuBridge via window.ksu directly.
            try {
                newFixedLengthResponse(Response.Status.OK, mime, file.readText())
            } catch (e: Exception) {
                newFixedLengthResponse(Response.Status.INTERNAL_ERROR, MIME_PLAINTEXT, e.message ?: "error")
            }
        } else {
            try {
                newChunkedResponse(Response.Status.OK, mime, file.inputStream().buffered())
            } catch (e: Exception) {
                newFixedLengthResponse(Response.Status.INTERNAL_ERROR, MIME_PLAINTEXT, e.message ?: "error")
            }
        }
    }

    private fun respond(session: IHTTPSession, uri: String, note: String?, response: Response): Response {
        response.addHeader("X-Content-Type-Options", "nosniff")
        response.addHeader("Referrer-Policy", "no-referrer")
        Log.i(TAG, "serve ${session.method} $uri -> ${response.status}${note?.let { " ($it)" } ?: ""}")
        return response
    }

    /** Disable HTTP caching and allow CORS so the WebView never serves a stale
     *  (shim-less) page and preloads with `crossorigin` (Vite builds) succeed. */


    private fun resolveSafely(root: File, relPath: String): File? {
        val canonicalRoot = root.canonicalFile
        val candidate = File(canonicalRoot, relPath)
        if (!candidate.canonicalPath.startsWith(canonicalRoot.canonicalPath + File.separator)) return null
        return candidate.takeIf { it.isFile }
    }

    private fun mimeFor(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
        "html", "htm" -> "text/html; charset=utf-8"
        "js" -> "application/javascript; charset=utf-8"
        "css" -> "text/css; charset=utf-8"
        "json" -> "application/json; charset=utf-8"
        "svg" -> "image/svg+xml"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "gif" -> "image/gif"
        "webp" -> "image/webp"
        "ico" -> "image/x-icon"
        "woff" -> "font/woff"
        "woff2" -> "font/woff2"
        "ttf" -> "font/ttf"
        "otf" -> "font/otf"
        "txt" -> "text/plain; charset=utf-8"
        "xml" -> "text/xml; charset=utf-8"
        "wasm" -> "application/wasm"
        else -> "application/octet-stream"
    }

    companion object {
        private const val SOCKET_READ_TIMEOUT = 5000

        /** Returns a free TCP port (race condition tolerable). */
        fun findFreePort(): Int {
            ServerSocket(0).use { return it.localPort }
        }
    }
}
