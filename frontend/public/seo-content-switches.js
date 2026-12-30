// 古籍导读静态页：按后台「内容显示控制」实时过滤「旧说摘录」。
// 页面在取得开关前通过 CSS 隐藏摘录区块；取得后逐条过滤，全部被隐藏时整块不显示。
(function () {
  'use strict'
  var CACHE_KEY = 'zw_hidden_content_categories'
  var TIMEOUT = 8000
  var sections = Array.prototype.slice.call(document.querySelectorAll('[data-excerpt-section]'))
  if (!sections.length) return

  function reveal(sec) { sec.setAttribute('data-excerpt-ready', '') }

  function apply(hidden) {
    var set = {}
    hidden.forEach(function (k) { set[String(k).toUpperCase()] = true })
    sections.forEach(function (sec) {
      var visible = 0
      Array.prototype.forEach.call(sec.querySelectorAll('dt'), function (dt) {
        var cats = (dt.getAttribute('data-content-categories') || '').split(',').filter(Boolean)
        var hide = cats.some(function (c) { return set[c] })
        var dd = dt.nextElementSibling
        dt.toggleAttribute('data-content-hidden', hide)
        if (dd && dd.tagName === 'DD') dd.toggleAttribute('data-content-hidden', hide)
        if (!hide) visible++
      })
      sec.toggleAttribute('data-excerpt-empty', visible === 0)
      reveal(sec)
    })
  }

  // 接口异常时：优先沿用本浏览器上次成功取得的开关；没有记录时按构建期内容显示。
  function fallback() {
    var cached = null
    try { cached = JSON.parse(localStorage.getItem(CACHE_KEY) || 'null') } catch (e) { cached = null }
    if (Array.isArray(cached)) apply(cached)
    else sections.forEach(reveal)
  }

  function load() {
    var ctrl = typeof AbortController === 'function' ? new AbortController() : null
    var timer = ctrl ? setTimeout(function () { ctrl.abort() }, TIMEOUT) : null
    fetch('/api/v1/site/public-config', { cache: 'no-store', credentials: 'same-origin', signal: ctrl ? ctrl.signal : undefined })
      .then(function (r) { if (!r.ok) throw new Error('HTTP ' + r.status); return r.json() })
      .then(function (body) {
        var list = body && body.data ? body.data.hiddenContentCategories : null
        if (!Array.isArray(list)) throw new Error('missing hiddenContentCategories')
        try { localStorage.setItem(CACHE_KEY, JSON.stringify(list)) } catch (e) { /* 忽略存储失败 */ }
        apply(list)
      })
      .catch(fallback)
      .then(function () { if (timer) clearTimeout(timer) })
  }

  load()
  // 从浏览器前进/后退缓存恢复时重新读取开关
  window.addEventListener('pageshow', function (e) { if (e.persisted) load() })
})()
