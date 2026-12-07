import { get, put } from '../net/Request.js'

// 业务接口层：与 cghtz 的 ApiX 一致，只负责路径与参数，返回 data 本体
const uid = (userId) => encodeURIComponent(userId)

export const ApiX = {
  // 关卡元信息：总数、页数、难度区间与起始页、块字典（首屏一次）
  async getLevelMeta() {
    const body = await get('/levels/meta')
    return body.data
  },

  // 关卡分页：难度为筛选条件，pageNum 是该难度内的页码；PageHelper 返回 { total, list }
  async getLevelPage(pageNum, pageSize, difficulty) {
    const body = await get('/levels/page', { pageNum, pageSize, difficulty })
    return body.data
  },

  // 单关：深链进入或翻页未覆盖时按需拉取
  async getLevel(levelId) {
    const body = await get(`/levels/${levelId}`)
    return body.data
  },

  // 用户进度：游标 + 全部通关记录（含摆法）
  async getProgress(userId) {
    const body = await get(`/progress/${uid(userId)}`)
    return body.data
  },

  // 保存单关记录（通关状态 + 摆法）
  async saveLevelRecord(userId, payload) {
    const body = await put(`/progress/${uid(userId)}/level`, payload)
    return body.data
  },

  // 保存最后尝试关卡
  async saveProfile(userId, lastAttemptLevelId) {
    const body = await put(`/progress/${uid(userId)}/profile`, { lastAttemptLevelId })
    return body.data
  }
}
