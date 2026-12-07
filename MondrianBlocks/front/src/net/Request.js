import { axiosInst } from './AxiosInst.js'

function get(url, params, config = {}) {
  return axiosInst({ url, method: 'GET', params, ...config })
}

function put(url, data, config = {}) {
  return axiosInst({ url, method: 'PUT', data, ...config })
}

function post(url, data, config = {}) {
  return axiosInst({ url, method: 'POST', data, ...config })
}

export { get, put, post }
