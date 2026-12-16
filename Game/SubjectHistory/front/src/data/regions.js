import cfg from './cfg.json'

/**
 * 中国省级行政区配置（从 cfg.json 读取，不含城市列表）
 */
export const PROVINCE_CITY_MAP = cfg.provinces

export function getProvinceMeta(provinceName) {
  return PROVINCE_CITY_MAP.find((p) => p.name === provinceName) || null
}
