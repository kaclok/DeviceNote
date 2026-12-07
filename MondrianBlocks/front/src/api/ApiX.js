import { get, put } from '../net/Request.js'

// 业务接口层：与 cghtz 的 ApiX 一致，只负责路径与参数，返回 data 本体
const uid = (userId) => encodeURIComponent(userId)

export const ApiX = {
  // 全部关卡（2000 条，含障碍与解法块）
  async getLevels() {
    const body = await get('/levels')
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
