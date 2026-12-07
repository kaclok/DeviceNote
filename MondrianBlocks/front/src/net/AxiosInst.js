import axios from 'axios'
import { API_BASE, OK_CODE, REQUEST_TIMEOUT } from './Config.js'

export const axiosInst = axios.create({
  baseURL: API_BASE,
  timeout: REQUEST_TIMEOUT
})

// 响应拦截：统一 {code, msg, data} 业务体，成功直接返回 body，失败抛 Error
axiosInst.interceptors.response.use(
  (resp) => {
    const body = resp.data
    if (body === null || typeof body !== 'object' || typeof body.code !== 'number') {
      return body
    }
    if (body.code === OK_CODE) return body
    const err = new Error(body.msg || `业务错误(code=${body.code})`)
    err.code = body.code
    err.body = body
    return Promise.reject(err)
  },
  (err) => {
    const body = err.response?.data
    const wrapped = new Error(body?.msg || err.message || '网络异常')
    wrapped.code = body?.code ?? -1
    wrapped.httpStatus = err.response?.status
    return Promise.reject(wrapped)
  }
)
