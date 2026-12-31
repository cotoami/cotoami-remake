// Browser-owned live properties. No render handle or application effects.
export function field(host, emit) {
  let input, list, props, revision, last, composing, fence, menu, active
  let lifetime, observer, pending
  const stop = () => {
    lifetime?.abort()
    observer?.disconnect()
    clearTimeout(fence)
    fence = pending = undefined
    composing = false
    dismiss()
  }
  function dismiss() {
    menu = false
    active = undefined
    if (!list) return
    list.hidePopover?.()
    list.hidden = true
    input.setAttribute('aria-expanded', 'false')
    input.removeAttribute('aria-activedescendant')
  }
  function place() {
    if (!menu || !list.isConnected) return
    const r = input.getBoundingClientRect()
    Object.assign(list.style, {
      left:r.left + 'px', width:r.width + 'px',
      top:(r.bottom + list.offsetHeight > innerHeight ? r.top - list.offsetHeight : r.bottom) + 'px'
    })
  }
  function show(direction) {
    if (composing || props.result !== revision || !list) return
    const keys = props.options.filter(k => k !== 'disabled')
    if (!menu) active = keys.includes(props.selected) ? props.selected :
      keys[direction === 'ArrowUp' ? keys.length - 1 : 0]
    else {
      let i = Math.max(0, keys.indexOf(active))
      switch (direction) {
        case 'ArrowDown': i = (i + 1) % keys.length; break
        case 'ArrowUp': i = i ? i - 1 : keys.length - 1; break
        case 'Home': i = 0; break
        case 'End': i = keys.length - 1; break
        case 'PageUp': i = Math.max(0, i - 5); break
        case 'PageDown': i = Math.min(keys.length - 1, i + 5)
      }
      active = keys[i]
    }
    menu = true
    list.hidden = false
    if (list.showPopover && !list.matches(':popover-open')) list.showPopover()
    input.setAttribute('aria-expanded', 'true')
    input.removeAttribute('aria-activedescendant')
    const token = revision
    list.replaceChildren(...props.options.map((k, i) => {
      const row = document.createElement('div')
      row.id = list.id + '-' + i
      row.textContent = k
      row.setAttribute('role', 'option')
      row.setAttribute('aria-selected', String(k === props.selected))
      row.setAttribute('aria-disabled', String(k === 'disabled'))
      if (k === active) input.setAttribute('aria-activedescendant', row.id)
      row.onmousedown = e => {
        e.preventDefault()
        e.stopPropagation()
        if (menu && list.contains(row) && token === revision && k !== 'disabled') choose(k)
      }
      return row
    }))
    place()
    const row = document.getElementById(input.getAttribute('aria-activedescendant'))
    if (row) {
      const y = row.offsetTop
      list.scrollTop = Math.max(y + row.offsetHeight - list.clientHeight, Math.min(y, list.scrollTop))
    }
  }
  function choose(key) {
    dismiss()
    send('choice', key)
  }
  function send(type, text) {
    emit(JSON.stringify({type, visit:props.visit, revision, text}))
  }
  function publish() {
    if (composing || last === input.value) return
    dismiss()
    pending = undefined
    last = input.value
    revision++
    send('edit', last)
  }
  function keydown(e) {
    if (composing || e.isComposing || e.keyCode === 229 || (fence && e.key === 'Enter')) {
      e.stopPropagation()
      return
    }
    if (list) {
      if (/^Arrow(Down|Up)$/.test(e.key) || (menu && /^(Home|End|PageUp|PageDown)$/.test(e.key)))
        show(e.key)
      else if (menu && e.key === 'Escape') {
        dismiss()
        input.value = ''
        publish()
      } else if (menu && (e.key === 'Enter' ||
          (e.key === 'Tab' && !e.shiftKey && active && active !== props.selected))) {
        if (active) choose(active)
      } else if (!input.value && props.selected && ['Delete','Backspace'].includes(e.key)) choose(null)
      else return
    } else if (e.key === 'Enter' && (e.ctrlKey || e.metaKey)) send('submit', last)
    else if (['Tab','Enter'].includes(e.key)) {
      const {value, selectionStart:a, selectionEnd:b} = input
      const start = value.lastIndexOf('\n', a - 1) + 1
      const enter = e.key === 'Enter'
      const at = enter ? a : start
      const removed = enter ? b - a : e.shiftKey ? /^ {0,2}/.exec(value.slice(start))[0].length : 0
      const insert = enter ? '\n' + (/^ *- /.exec(value.slice(start,a))?.[0] ?? '') : e.shiftKey ? '' : '  '
      const text = value.slice(0,at) + insert + value.slice(at + removed)
      const shift = i => Math.max(start, i + insert.length - removed)
      pending = {value,a,b,text,from:enter ? a + insert.length : shift(a),to:shift(b)}
      send('transform', text)
    } else return
    e.preventDefault()
    e.stopPropagation()
  }
  function sync() {
    if (!input || list) return
    for (const layer of host.querySelectorAll('.highlight,.numbers')) {
      const max = input.scrollHeight - input.clientHeight
      layer.scrollTop = max > 0 ? input.scrollTop / max * (layer.scrollHeight - layer.clientHeight) : 0
      if (layer.className === 'highlight') layer.scrollLeft = input.scrollLeft
    }
  }
  function measure() {
    if (list || !input.clientWidth) return
    const [,highlight,numbers,mirror] = host.children
    highlight.style.width = mirror.style.width = input.clientWidth + 'px'
    const lines = last.split('\n')
    for (const layer of [mirror,highlight,numbers]) {
      layer.replaceChildren(...lines.map((text,i) => {
        const row = document.createElement('div')
        row.textContent = layer === numbers ? String(i+1) : text || '\u200b'
        if (layer === highlight && text.startsWith('-')) row.style.color = 'blue'
        return row
      }))
    }
    const heights = Array.from(mirror.children, n => n.getBoundingClientRect().height)
    heights.forEach((h,i) => numbers.children[i].style.height = h + 'px')
    sync()
  }
  function update(next) {
    const fresh = props?.visit !== next.visit || input !== host.firstElementChild
    const popup = host.querySelector('[role=listbox]')
    if (fresh || list !== popup) {
      const reopen = !fresh && menu
      stop()
      input = host.firstElementChild
      list = popup
      if (fresh) {
        revision = next.revision
        last = next.text
        if (input.value !== last) input.value = last
      }
      dismiss()
      lifetime = new AbortController()
      const {signal} = lifetime
      const on = (type, fn) => input.addEventListener(type, fn, {signal})
      on('compositionstart', () => {
        clearTimeout(fence)
        fence = pending = undefined
        composing = true
        dismiss()
      })
      on('compositionend', () => {
        if (!composing) return
        composing = false
        fence = setTimeout(() => { fence = undefined }, 0)
        publish()
      })
      on('blur', () => {
        if (composing && input.value !== last) input.value = last
        composing = false
        clearTimeout(fence)
        fence = pending = undefined
        dismiss()
        send('blur', last)
      })
      on('input', publish)
      on('keydown', keydown)
      on('scroll', sync)
      host.addEventListener('click', e => e.stopPropagation(), {signal})
      const refresh = () => { if (!signal.aborted) list ? place() : measure() }
      observer = new ResizeObserver(refresh)
      observer.observe(input)
      if (list) {
        document.addEventListener('scroll', refresh, {signal,capture:true})
        window.addEventListener('resize', refresh, {signal})
        menu = reopen
      }
    }
    props = {...next}
    if (pending && next.revision > revision) {
      const {value,a,b,text,from,to} = pending
      pending = undefined
      if (text === next.text && input.value === value && input.selectionStart === a &&
          input.selectionEnd === b && document.activeElement === input) {
        last = input.value = text
        input.setSelectionRange(from,to)
        revision = next.revision
      }
    }
    if (menu) show()
    measure()
  }
  function valid(text) {
    return pending?.text === text && input.value === pending.value &&
      input.selectionStart === pending.a && input.selectionEnd === pending.b &&
      document.activeElement === input
  }
  return {update, dispose:stop, place, valid, get guarded() { return !!fence }}
}
