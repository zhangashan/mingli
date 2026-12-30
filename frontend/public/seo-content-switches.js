// 古籍导读静态页：按「内容显示控制」与「按用户开放」加载带类别的「旧说摘录」。
// SEC-05：带内容类别的摘录不写入静态 HTML，页面里只有空占位（dt/dd[data-excerpt-slot][data-excerpt-id]）。
// 已登录用户由本脚本请求 GET /api/v1/site/seo-excerpts?page=<页面路径>（带用户 JWT），
// 后端按当前用户的有效隐藏集合过滤后返回其有权查看的带类别摘录，脚本用 textContent 填入对应占位并显示。
// 生效规则：某类别对该访问者显示 = 全局开关为显示 AND 该访问者是已登录用户且被单独开放；未登录访客视为未授权。
// 未登录、请求失败、响应无效或登录状态变化时，占位保持为空并隐藏；不带类别的摘录照常静态输出，不受影响。
(function () {
  'use strict'
  var TOKEN_KEYS = ['foresight.live.accessToken', 'foresight.mock.accessToken']
  var TIMEOUT = 8000
  var sections = Array.prototype.slice.call(document.querySelectorAll('[data-excerpt-section]'))
  if (!sections.length) return

  function slots() {
    return Array.prototype.slice.call(document.querySelectorAll('[data-excerpt-slot]'))
  }

  // 清空并隐藏全部占位，避免沿用上一位登录用户取回的内容。
  function clearSlots() {
    slots().forEach(function (el) {
      el.textContent = ''
      el.removeAttribute('data-excerpt-filled')
    })
  }

  function fillSlots(excerpts) {
    var byId = {}
    excerpts.forEach(function (e) {
      if (e && typeof e.id === 'string' && typeof e.title === 'string' && typeof e.text === 'string') byId[e.id] = e
    })
    slots().forEach(function (el) {
      var e = byId[el.getAttribute('data-excerpt-id')]
      if (!e) return
      el.textContent = el.tagName === 'DT' ? e.title : e.text
      el.setAttribute('data-excerpt-filled', '')
    })
  }

  // 区块内没有任何可见条目（静态条目或已填入的占位）时隐藏整个区块。
  function finish() {
    sections.forEach(function (sec) {
      var visible = 0
      Array.prototype.forEach.call(sec.querySelectorAll('dt'), function (dt) {
        if (!dt.hasAttribute('data-excerpt-slot') || dt.hasAttribute('data-excerpt-filled')) visible++
      })
      sec.toggleAttribute('data-excerpt-empty', visible === 0)
      sec.setAttribute('data-excerpt-ready', '')
    })
  }

  function readToken() {
    for (var i = 0; i < TOKEN_KEYS.length; i++) {
      try {
        var raw = localStorage.getItem(TOKEN_KEYS[i])
        if (!raw) continue
        var v = JSON.parse(raw)
        if (typeof v === 'string' && v) return v
      } catch (e) { /* 忽略 */ }
    }
    return null
  }

  function pagePath() {
    var p = location.pathname || '/'
    p = p.replace(/index\.html$/i, '')
    if (p.charAt(p.length - 1) !== '/') p += '/'
    return p
  }

  var seq = 0
  var lastToken = readToken()

  function load() {
    var my = ++seq
    var token = readToken()
    lastToken = token
    clearSlots()
    // 未登录访客：不请求接口，带类别的摘录保持为空。
    if (!token) { finish(); return }
    finish()
    var ctrl = typeof AbortController === 'function' ? new AbortController() : null
    var timer = ctrl ? setTimeout(function () { ctrl.abort() }, TIMEOUT) : null
    fetch('/api/v1/site/seo-excerpts?page=' + encodeURIComponent(pagePath()), {
      cache: 'no-store',
      credentials: 'same-origin',
      headers: { Authorization: 'Bearer ' + token, Accept: 'application/json' },
      signal: ctrl ? ctrl.signal : undefined
    })
      .then(function (r) { if (!r.ok) throw new Error('HTTP ' + r.status); return r.json() })
      .then(function (body) {
        if (my !== seq) return
        if (readToken() !== token) { load(); return }
        var list = body && body.data ? body.data.excerpts : null
        if (!Array.isArray(list)) { clearSlots(); finish(); return }
        clearSlots()
        fillSlots(list)
        finish()
      })
      .catch(function () { if (my === seq) { clearSlots(); finish() } })
      .then(function () { if (timer) clearTimeout(timer) })
  }

  load()
  // 从浏览器前进/后退缓存恢复时重新判断（管理员可能已修改开放或全局开关）
  window.addEventListener('pageshow', function (e) { if (e.persisted) load() })
  // 其他标签页登录 / 退出 / 切换账号
  window.addEventListener('storage', function (e) {
    if (e.key === null || TOKEN_KEYS.indexOf(e.key) >= 0) {
      if (readToken() !== lastToken) load()
    }
  })
  // 回到本页时重新拉取：登录状态变化，或管理员修改了开放 / 全局开关
  window.addEventListener('focus', function () { load() })
  document.addEventListener('visibilitychange', function () { if (!document.hidden) load() })
})()
