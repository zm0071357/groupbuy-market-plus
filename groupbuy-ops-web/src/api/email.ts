const emailPattern = /^[a-z0-9!#$%&'*+/=?^_`{|}~-]+(?:\.[a-z0-9!#$%&'*+/=?^_`{|}~-]+)*@[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?(?:\.[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?)+$/

export function validEmail(email: string) {
  return email.length <= 254 && email.indexOf('@') <= 64 && emailPattern.test(email)
}

export function validEmailCode(code: string) {
  return /^[0-9]{6}$/.test(code)
}
