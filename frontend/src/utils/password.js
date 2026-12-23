import CryptoJS from 'crypto-js'

const SALT = 'xr'

export function encryptPassword(raw) {
  return CryptoJS.MD5(SALT + raw).toString()
}
