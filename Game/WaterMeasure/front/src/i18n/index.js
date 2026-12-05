import { reactive } from 'vue'
import { appConfig } from '../config/appConfig'

const STORAGE_KEY = 'water_puzzle_lang'

const messages = {
  cn: {
    'app.title': '趣味量水',
    'hub.continue': '继续',
    'hub.continueTip': '继续第 {n} 关',
    'hub.cleared': '通关',
    'hub.par': '标准{n}步',
    'hub.best': '最佳{n}步',
    'hub.help': '游戏玩法说明',
    'hub.rules.title': '游戏玩法说明',
    'hub.rules.banner': '拖拽水缸 W 与试管 A、B 推演水量',
    'hub.rules.r1t': '拖水缸 W ➔ 碰杯 A/B 松手',
    'hub.rules.r1d': '将目标水杯直接盛满',
    'hub.rules.r2t': '拖杯 A ➔ 碰杯 B 松手（或 B ➔ A）',
    'hub.rules.r2d': '能装下则全倒空，装不下则倒满目标水杯并保留余数',
    'hub.rules.r3t': '拖杯 A/B ➔ 碰水缸 W 松手',
    'hub.rules.r3d': '将该水杯里的水全部倒空',
    'hub.gotIt': '我知道了',
    'settings.title': '设置',
    'settings.language': '语言',
    'settings.langHint': '仅支持中文 / English',
    'common.back': '返回',

    'game.level': '第 {n} 关',
    'game.targetPre': '目标:',
    'game.stepsPre': '当前步数:',
    'game.undo': '撤销',
    'game.reset': '重置',
    'game.next': '下一关',
    'game.hint': '提示',
    'game.back': '返回关卡',

    'vessel.wEndless': '无限水缸 W',
    'vessel.w': '容器 W',
    'vessel.a': '水杯 A',
    'vessel.b': '水杯 B',

    'panel.title': '倒水数学推演过程',
    'panel.steps': '{n} 步',
    'panel.empty': '例如：',
    'panel.placeholder': '拖动容器并松手开始记录数学算式...',

    'victory.title': '推演成功！',
    'victory.pre': '成功量出',
    'victory.mid': '水，共用了',
    'victory.post': '步！',
    'victory.replay': '再玩一次',
    'victory.next': '下一关',
    'victory.back': '返回关卡',

    'log.fill': '水缸 W ➔ 盛满水杯 {cup} ({cap}L)',
    'log.drain': '水杯 {cup} ➔ 倒入水缸 W 清空',
    'log.pour': '水杯 {src} ➔ 倒入水杯 {dst}',
    'desc.fill': '将水杯 {cup} 盛满至 {cap}L',
    'desc.drain': '清空水杯 {cup} 中的 {prev}L 水',
    'desc.fits': '水杯 {dst} 可盛下全部 {amt}L 水，水杯 {dst} 变为 {next}L，水杯 {src} 变空 (0L)',
    'desc.partialSome': '水杯 {dst} 已有 {d}L，剩余空间 {space}L；水杯 {src} 倒满 {dst} 后剩余 {remain}L',
    'desc.partialEmpty': '水杯 {dst} 盛不下 {amt}L，装满 {cap}L 后，水杯 {src} 剩余 {remain}L'
  },
  en: {
    'app.title': 'Water Measure',
    'hub.continue': 'Continue',
    'hub.continueTip': 'Continue level {n}',
    'hub.cleared': 'Cleared',
    'hub.par': 'Par {n}',
    'hub.best': 'Best {n}',
    'hub.help': 'How to play',
    'hub.rules.title': 'How to play',
    'hub.rules.banner': 'Drag jug W and tubes A, B to work out the water',
    'hub.rules.r1t': 'Drag jug W ➔ release on cup A/B',
    'hub.rules.r1d': 'Fills the target cup to the brim',
    'hub.rules.r2t': 'Drag cup A onto cup B (or B onto A)',
    'hub.rules.r2d': 'If it fits, the source empties; otherwise the target fills up and the rest stays',
    'hub.rules.r3t': 'Drag cup A/B ➔ release on jug W',
    'hub.rules.r3d': 'Empties that cup completely',
    'hub.gotIt': 'Got it',
    'settings.title': 'Settings',
    'settings.language': 'Language',
    'settings.langHint': 'Chinese / English only',
    'common.back': 'Back',

    'game.level': 'Level {n}',
    'game.targetPre': 'Target:',
    'game.stepsPre': 'Steps:',
    'game.undo': 'Undo',
    'game.reset': 'Reset',
    'game.next': 'Next',
    'game.hint': 'Hint',
    'game.back': 'Back to levels',

    'vessel.wEndless': 'Endless jug W',
    'vessel.w': 'Jug W',
    'vessel.a': 'Cup A',
    'vessel.b': 'Cup B',

    'panel.title': 'Pouring math walkthrough',
    'panel.steps': '{n} steps',
    'panel.empty': 'e.g.',
    'panel.placeholder': 'Drag a vessel and release to start logging the math...',

    'victory.title': 'Solved!',
    'victory.pre': 'You measured',
    'victory.mid': 'of water in',
    'victory.post': 'steps!',
    'victory.replay': 'Play again',
    'victory.next': 'Next level',
    'victory.back': 'Back to levels',

    'log.fill': 'Jug W ➔ fill cup {cup} ({cap}L)',
    'log.drain': 'Cup {cup} ➔ empty into jug W',
    'log.pour': 'Cup {src} ➔ pour into cup {dst}',
    'desc.fill': 'Fill cup {cup} up to {cap}L',
    'desc.drain': 'Empty {prev}L from cup {cup}',
    'desc.fits': 'Cup {dst} holds all {amt}L — cup {dst} now {next}L, cup {src} empty (0L)',
    'desc.partialSome': 'Cup {dst} already has {d}L, {space}L free — after filling it, cup {src} keeps {remain}L',
    'desc.partialEmpty': 'Cup {dst} cannot hold {amt}L — once full at {cap}L, cup {src} keeps {remain}L'
  }
}

export const langState = reactive({ lang: 'cn' })

function isSupported(lang) {
  return Boolean(messages[lang]) && appConfig.supportedLangs.includes(lang)
}

export function setLang(lang) {
  if (!isSupported(lang)) return
  langState.lang = lang
  try {
    localStorage.setItem(STORAGE_KEY, lang)
  } catch (e) {
    /* ignore */
  }
  applyDocumentLang()
}

/** 同步 <html lang> 与页面标题 */
function applyDocumentLang() {
  if (typeof document === 'undefined') return
  document.documentElement.lang = langState.lang === 'en' ? 'en' : 'zh-CN'
  document.title = t('app.title')
}

/** 用 gd.json 的配置初始化语言，用户上次的选择优先 */
export function initLang() {
  const saved = readSaved()
  if (saved && isSupported(saved)) {
    langState.lang = saved
  } else if (isSupported(appConfig.lang)) {
    langState.lang = appConfig.lang
  } else {
    langState.lang = appConfig.supportedLangs[0] || 'cn'
  }
  applyDocumentLang()
}

function readSaved() {
  try {
    return localStorage.getItem(STORAGE_KEY)
  } catch (e) {
    return null
  }
}

/** 取文案，{token} 形式占位 */
export function t(key, params) {
  const dict = messages[langState.lang] || messages.cn
  const raw = dict[key] != null ? dict[key] : messages.cn[key] != null ? messages.cn[key] : key
  if (!params) return raw
  return raw.replace(/\{(\w+)\}/g, (m, name) => (params[name] != null ? String(params[name]) : m))
}
