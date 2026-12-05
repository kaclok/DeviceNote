import { reactive } from 'vue'

/**
 * gd.json 固定配置（动静分离中的"静"）
 * 运行期通过 fetch 读取，改配置不需要重新构建。
 */
const DEFAULT_CONFIG = {
  totalLevels: 50,
  pageSize: 10,
  lang: 'cn',
  supportedLangs: ['cn', 'en']
}

const SUPPORTED = ['cn', 'en']
const MAX_LEVELS = 200
const MAX_PAGE_SIZE = 50

export const appConfig = reactive({ ...DEFAULT_CONFIG })

function normalize(raw) {
  const cfg = { ...DEFAULT_CONFIG }
  if (!raw || typeof raw !== 'object') return cfg

  const total = Number(raw.totalLevels)
  if (Number.isFinite(total) && total >= 1) {
    cfg.totalLevels = Math.min(MAX_LEVELS, Math.floor(total))
  }

  const size = Number(raw.pageSize)
  if (Number.isFinite(size) && size >= 1) {
    cfg.pageSize = Math.min(MAX_PAGE_SIZE, Math.floor(size))
  }

  if (Array.isArray(raw.supportedLangs)) {
    const langs = raw.supportedLangs.filter((l) => SUPPORTED.includes(l))
    if (langs.length) cfg.supportedLangs = Array.from(new Set(langs))
  }

  if (SUPPORTED.includes(raw.lang) && cfg.supportedLangs.includes(raw.lang)) {
    cfg.lang = raw.lang
  }

  return cfg
}

export async function loadAppConfig() {
  try {
    const res = await fetch(`${import.meta.env.BASE_URL}gd.json`, { cache: 'no-cache' })
    if (res.ok) Object.assign(appConfig, normalize(await res.json()))
  } catch (e) {
    // 读不到配置时静默回落到默认值，保证游戏可用
  }
  return appConfig
}
