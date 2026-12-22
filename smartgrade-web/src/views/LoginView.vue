<script setup>
import { computed, onBeforeUnmount, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { api, friendlyErrorMessage } from '../api.js'
import { notify, setSession } from '../session.js'
import { EMAIL_HINT, isValidEmail } from '../email.js'

const router = useRouter()
const username = ref('teacher1')
const password = ref('Teach2026')
const loading = ref(false)
const showPassword = ref(false)
const mode = ref('login')
const registerUsername = ref('')
const registerName = ref('')
const registerPassword = ref('')
const confirmPassword = ref('')
const registerEmail = ref('')
const registerEmailCode = ref('')
const registerDemoCode = ref('')
const registerCodeSending = ref(false)
const registerCooldown = ref(0)
const registerRole = ref('')
const showRegisterPassword = ref(false)
const nameComposing = ref(false)
const touched = reactive({ username: false, name: false, email: false, code: false, password: false, confirm: false })
const roleTouched = ref(false)
const resetAccount = ref('')
const resetEmail = ref('')
const resetCode = ref('')
const resetPassword = ref('')
const resetConfirmPassword = ref('')
const resetDemoCode = ref('')
const resetCodeSending = ref(false)
const resetCooldown = ref(0)
const showResetPassword = ref(false)
const showResetConfirmPassword = ref(false)
const resetTouched = reactive({ account: false, email: false, code: false, password: false, confirm: false })
let registerCooldownTimer
let resetCooldownTimer
const usernameValid = computed(() => /^[A-Za-z0-9_]{4,32}$/.test(registerUsername.value.trim()))
const nameValid = computed(() => /^\p{Script=Han}{2,10}$/u.test(registerName.value.trim()))
const registerEmailValid = computed(() => isValidEmail(registerEmail.value))
const registerCodeValid = computed(() => /^\d{6}$/.test(registerEmailCode.value.trim()))
const passwordValid = computed(() => /^(?=.{8,20}$)(?=.*[A-Za-z])(?=.*[0-9])\S+$/.test(registerPassword.value))
const confirmValid = computed(() => confirmPassword.value.length > 0 && confirmPassword.value === registerPassword.value)
const resetEmailValid = computed(() => isValidEmail(resetEmail.value))
const resetCodeValid = computed(() => /^\d{6}$/.test(resetCode.value.trim()))
const resetPasswordValid = computed(() => /^(?=.{8,20}$)(?=.*[A-Za-z])(?=.*[0-9])\S+$/.test(resetPassword.value))
const resetConfirmValid = computed(() => resetConfirmPassword.value.length > 0 && resetConfirmPassword.value === resetPassword.value)
const heading = computed(() => mode.value === 'login' ? '进入同标阅卷' : mode.value === 'register' ? '注册账号' : '找回密码')

function keepOnlyHanName(event) {
  const cleaned = Array.from(event.target.value)
    .filter((character) => /\p{Script=Han}/u.test(character))
    .join('')
    .slice(0, 10)
  registerName.value = cleaned
  event.target.value = cleaned
}

function handleRegisterNameInput(event) {
  touched.name = true
  if (!nameComposing.value) keepOnlyHanName(event)
}

function finishRegisterNameComposition(event) {
  nameComposing.value = false
  keepOnlyHanName(event)
}

function startCooldown(target) {
  target.value = 60
  if (target === registerCooldown) {
    window.clearInterval(registerCooldownTimer)
    registerCooldownTimer = window.setInterval(() => {
      target.value -= 1
      if (target.value <= 0) window.clearInterval(registerCooldownTimer)
    }, 1000)
  } else {
    window.clearInterval(resetCooldownTimer)
    resetCooldownTimer = window.setInterval(() => {
      target.value -= 1
      if (target.value <= 0) window.clearInterval(resetCooldownTimer)
    }, 1000)
  }
}

async function sendRegisterCode() {
  touched.username = true
  touched.email = true
  if (!usernameValid.value || !registerEmailValid.value) {
    notify('请先填写正确的账号和邮箱', true)
    return
  }
  registerCodeSending.value = true
  try {
    const data = await api('/api/auth/register-code', {
      method: 'POST',
      body: { username: registerUsername.value, email: registerEmail.value },
    })
    registerDemoCode.value = data.demoCode || ''
    startCooldown(registerCooldown)
    notify(data.demoCode ? `模拟邮箱验证码：${data.demoCode}（仅模拟模式显示）` : '验证码请求已提交，请查收 QQ 邮箱；若未收到，请检查垃圾箱或广告邮件。')
  } catch (error) {
    notify(friendlyErrorMessage(error), true)
  } finally {
    registerCodeSending.value = false
  }
}

async function sendResetCode() {
  resetTouched.account = true
  resetTouched.email = true
  if (!resetAccount.value.trim() || !resetEmailValid.value) {
    notify('请先填写账号和正确的绑定邮箱', true)
    return
  }
  resetCodeSending.value = true
  try {
    const data = await api('/api/auth/password-reset-code', {
      method: 'POST',
      body: { account: resetAccount.value, email: resetEmail.value },
    })
    resetDemoCode.value = data.demoCode || ''
    startCooldown(resetCooldown)
    notify(data.demoCode ? `模拟邮箱验证码：${data.demoCode}（仅模拟模式显示）` : '若账号与 QQ 邮箱匹配，验证码请求已提交，请查收 QQ 邮箱；若未收到，请检查垃圾箱或广告邮件。')
  } catch (error) {
    notify(friendlyErrorMessage(error), true)
  } finally {
    resetCodeSending.value = false
  }
}

async function login() {
  const account = username.value.trim()
  loading.value = true
  try {
    const data = await api('/api/auth/login', {
      method: 'POST',
      body: { username: account, password: password.value },
    })
    setSession(data)
    notify(`欢迎，${data.name}`)
    router.push('/workspace')
  } catch (error) {
    if (error.code === 40401) {
      registerUsername.value = account.trim()
      touched.username = true
      password.value = ''
      mode.value = 'register'
      notify('账号未注册，请填写资料完成注册')
      return
    }
    notify(friendlyErrorMessage(error), true)
  } finally {
    loading.value = false
  }
}

async function register() {
  if (loading.value) return
  touched.username = true
  touched.name = true
  touched.email = true
  touched.code = true
  touched.password = true
  touched.confirm = true
  roleTouched.value = true
  if (!registerUsername.value.trim() || !registerName.value.trim() || !registerEmail.value.trim()
      || !registerEmailCode.value.trim() || !registerPassword.value
      || !confirmPassword.value || !registerRole.value) {
    notify('请完整填写注册信息', true)
    return
  }
  if (!usernameValid.value || !nameValid.value || !registerEmailValid.value || !registerCodeValid.value
      || !passwordValid.value || !confirmValid.value) {
    notify('请按红色提示修改注册信息', true)
    return
  }
  loading.value = true
  try {
    const data = await api('/api/auth/register', {
      method: 'POST',
      body: {
        username: registerUsername.value,
        displayName: registerName.value,
        email: registerEmail.value,
        emailCode: registerEmailCode.value,
        password: registerPassword.value,
        confirmPassword: confirmPassword.value,
        role: registerRole.value,
      },
    })
    username.value = data.username
    password.value = ''
    registerPassword.value = ''
    confirmPassword.value = ''
    registerEmailCode.value = ''
    registerDemoCode.value = ''
    registerRole.value = ''
    roleTouched.value = false
    mode.value = 'login'
    notify('注册成功，请用新账号登录')
  } catch (error) {
    notify(friendlyErrorMessage(error), true)
  } finally {
    loading.value = false
  }
}

async function submitPasswordReset() {
  if (loading.value) return
  resetTouched.account = true
  resetTouched.email = true
  resetTouched.code = true
  resetTouched.password = true
  resetTouched.confirm = true
  if (!resetAccount.value.trim() || !resetEmail.value.trim() || !resetCode.value.trim()
      || !resetPassword.value || !resetConfirmPassword.value) {
    notify('请完整填写找回密码信息', true)
    return
  }
  if (!resetEmailValid.value || !resetCodeValid.value || !resetPasswordValid.value || !resetConfirmValid.value) {
    notify('请按红色提示修改找回密码信息', true)
    return
  }
  loading.value = true
  try {
    await api('/api/auth/password-reset', {
      method: 'POST',
      body: {
        account: resetAccount.value,
        email: resetEmail.value,
        code: resetCode.value,
        newPassword: resetPassword.value,
        confirmPassword: resetConfirmPassword.value,
      },
    })
    username.value = resetAccount.value.trim()
    password.value = ''
    resetCode.value = ''
    resetPassword.value = ''
    resetConfirmPassword.value = ''
    resetDemoCode.value = ''
    showResetPassword.value = false
    showResetConfirmPassword.value = false
    mode.value = 'login'
    notify('密码已重新设置，账号锁定同时解除，请登录')
  } catch (error) {
    notify(friendlyErrorMessage(error), true)
  } finally {
    loading.value = false
  }
}

onBeforeUnmount(() => {
  window.clearInterval(registerCooldownTimer)
  window.clearInterval(resetCooldownTimer)
})
</script>

<template>
  <div class="login-page">
    <section class="login-story">
      <div class="brand login-brand">
        <span class="brand-mark">阅</span>
        <div>
          <strong>同标阅卷</strong>
          <small>CONSISTENT GRADING</small>
        </div>
      </div>
      <div class="story-copy">
        <p class="eyebrow light">统一评分规则 · 前后一致给分</p>
        <h1>前后同尺度，<br />主观同标准。</h1>
        <p>
          同一套评分规则贯穿整批答卷，让前后的给分尺度一致，让主观题判断有统一标准。
          关键词证据辅助复核，每一份最终成绩由教师确认。
        </p>
        <div class="story-grid">
          <div><b>同尺度</b><span>前后评分保持一致</span></div>
          <div><b>有依据</b><span>逐项呈现给分证据</span></div>
          <div><b>可复核</b><span>教师确认最终成绩</span></div>
        </div>
      </div>
    </section>

    <section class="login-panel">
      <form class="login-card" @submit.prevent="mode === 'login' ? login() : mode === 'register' ? register() : submitPasswordReset()">
        <p class="eyebrow">教师工作台</p>
        <h2>{{ heading }}</h2>
        <div class="auth-switch" aria-label="账号操作">
          <button type="button" :class="{ active: mode === 'login' }" @click="mode = 'login'">登录</button>
          <button type="button" :class="{ active: mode === 'register' }" @click="mode = 'register'">注册</button>
        </div>
        <template v-if="mode === 'login'">
          <p class="muted">输入已有账号和密码登录。</p>
          <label>账号<input v-model="username" autocomplete="username" placeholder="请输入账号" /></label>
          <label>
            密码
            <span class="password-field">
              <input v-model="password" :type="showPassword ? 'text' : 'password'"
                autocomplete="current-password" placeholder="请输入密码" />
              <button type="button" class="password-toggle"
                :aria-label="showPassword ? '隐藏密码' : '显示密码'"
                @click="showPassword = !showPassword">{{ showPassword ? '隐藏' : '显示' }}</button>
            </span>
          </label>
          <button class="primary wide" :disabled="loading">{{ loading ? '正在登录…' : '进入工作台' }}</button>
          <button type="button" class="text-button forgot-password" @click="mode = 'reset'">忘记密码？</button>
          <p class="demo-tip">演示账号：teacher1 / Teach2026 · assistant1 / Assist2026</p>
        </template>
        <template v-else-if="mode === 'register'">
          <p class="muted">可注册教师或助教；注册成功后再登录。</p>
          <label>账号<input v-model="registerUsername" autocomplete="username" placeholder="4–32位字母、数字或下划线"
              :class="{ 'input-invalid': touched.username && !usernameValid }"
              :aria-invalid="touched.username && !usernameValid" @input="touched.username = true" /></label>
          <small :class="['register-hint', { 'hint-invalid': touched.username && !usernameValid }]">4–32位字母、数字或下划线</small>
          <label>姓名<input :value="registerName" autocomplete="name" placeholder="请输入2–10个汉字" maxlength="10"
              :class="{ 'input-invalid': touched.name && !nameValid }"
              :aria-invalid="touched.name && !nameValid"
              @compositionstart="nameComposing = true"
              @compositionend="finishRegisterNameComposition"
              @input="handleRegisterNameInput" /></label>
          <small :class="['register-hint', { 'hint-invalid': touched.name && !nameValid }]">只允许2–10个汉字</small>
          <label>邮箱<input v-model="registerEmail" type="email" autocomplete="email" placeholder="name@qq.com"
              :class="{ 'input-invalid': touched.email && !registerEmailValid }"
              :aria-invalid="touched.email && !registerEmailValid" @input="touched.email = true" /></label>
          <small :class="['register-hint', { 'hint-invalid': touched.email && !registerEmailValid }]">{{ EMAIL_HINT }}</small>
          <div class="verification-row">
            <label>邮箱验证码<input v-model="registerEmailCode" inputmode="numeric" maxlength="6" placeholder="6位数字"
                :class="{ 'input-invalid': touched.code && !registerCodeValid }"
                :aria-invalid="touched.code && !registerCodeValid" @input="touched.code = true" /></label>
            <button type="button" class="secondary verification-button"
              :disabled="registerCodeSending || registerCooldown > 0 || !usernameValid || !registerEmailValid"
              @click="sendRegisterCode">
              {{ registerCodeSending ? '发送中…' : registerCooldown > 0 ? `${registerCooldown}秒后重发` : '获取验证码' }}
            </button>
          </div>
          <p v-if="registerDemoCode" class="demo-code">当前为模拟邮箱，验证码：{{ registerDemoCode }}</p>
          <div class="register-role-field">
            <span class="register-role-label">身份</span>
            <div class="register-role-buttons" :class="{ 'role-invalid': roleTouched && !registerRole }" role="group" aria-label="选择身份">
              <button type="button" :class="{ selected: registerRole === 'TEACHER' }" :aria-pressed="registerRole === 'TEACHER'" @click="registerRole = 'TEACHER'; roleTouched = true">教师</button>
              <button type="button" :class="{ selected: registerRole === 'ASSISTANT' }" :aria-pressed="registerRole === 'ASSISTANT'" @click="registerRole = 'ASSISTANT'; roleTouched = true">助教</button>
            </div>
            <small v-if="roleTouched && !registerRole" class="register-hint hint-invalid">请选择教师或助教</small>
          </div>
          <label>
            密码
            <span class="password-field">
              <input v-model="registerPassword" :type="showRegisterPassword ? 'text' : 'password'"
                autocomplete="new-password" placeholder="8–20位，包含字母和数字"
                :class="{ 'input-invalid': touched.password && !passwordValid }"
                :aria-invalid="touched.password && !passwordValid" @input="touched.password = true" />
              <button type="button" class="password-toggle"
                :aria-label="showRegisterPassword ? '隐藏密码' : '显示密码'"
                @click="showRegisterPassword = !showRegisterPassword">{{ showRegisterPassword ? '隐藏' : '显示' }}</button>
            </span>
            <small :class="['register-hint', { 'hint-invalid': touched.password && !passwordValid }]">8–20位，包含字母和数字，不含空格</small>
          </label>
          <label>确认密码<input v-model="confirmPassword" type="password" autocomplete="new-password" placeholder="再次输入密码"
              :class="{ 'input-invalid': touched.confirm && !confirmValid }"
              :aria-invalid="touched.confirm && !confirmValid" @input="touched.confirm = true" /></label>
          <small v-if="touched.confirm && !confirmValid" class="register-hint hint-invalid">两次输入的密码须一致</small>
          <button class="primary wide" :disabled="loading">{{ loading ? '正在注册…' : '注册账号' }}</button>
        </template>
        <template v-else>
          <p class="muted">输入账号、注册邮箱和验证码，重新设置密码并解除登录锁定。</p>
          <label>账号<input v-model="resetAccount" autocomplete="username" placeholder="请输入账号"
              :class="{ 'input-invalid': resetTouched.account && !resetAccount.trim() }"
              @input="resetTouched.account = true" /></label>
          <label>绑定邮箱<input v-model="resetEmail" type="email" autocomplete="email" placeholder="name@qq.com"
              :class="{ 'input-invalid': resetTouched.email && !resetEmailValid }"
              :aria-invalid="resetTouched.email && !resetEmailValid" @input="resetTouched.email = true" /></label>
          <small :class="['register-hint', { 'hint-invalid': resetTouched.email && !resetEmailValid }]">{{ EMAIL_HINT }}</small>
          <div class="verification-row">
            <label>邮箱验证码<input v-model="resetCode" inputmode="numeric" maxlength="6" placeholder="6位数字"
                :class="{ 'input-invalid': resetTouched.code && !resetCodeValid }"
                :aria-invalid="resetTouched.code && !resetCodeValid" @input="resetTouched.code = true" /></label>
            <button type="button" class="secondary verification-button"
              :disabled="resetCodeSending || resetCooldown > 0 || !resetAccount.trim() || !resetEmailValid"
              @click="sendResetCode">
              {{ resetCodeSending ? '发送中…' : resetCooldown > 0 ? `${resetCooldown}秒后重发` : '获取验证码' }}
            </button>
          </div>
          <p v-if="resetDemoCode" class="demo-code">当前为模拟邮箱，验证码：{{ resetDemoCode }}</p>
          <label>
            新密码
            <span class="password-field">
              <input v-model="resetPassword" :type="showResetPassword ? 'text' : 'password'"
                autocomplete="new-password" placeholder="8–20位，包含字母和数字"
                :class="{ 'input-invalid': resetTouched.password && !resetPasswordValid }"
                :aria-invalid="resetTouched.password && !resetPasswordValid" @input="resetTouched.password = true" />
              <button type="button" class="password-toggle"
                :aria-label="showResetPassword ? '隐藏新密码' : '显示新密码'"
                @click="showResetPassword = !showResetPassword">{{ showResetPassword ? '隐藏' : '显示' }}</button>
            </span>
            <small :class="['register-hint', { 'hint-invalid': resetTouched.password && !resetPasswordValid }]">8–20位，包含字母和数字，不含空格</small>
          </label>
          <label>
            确认新密码
            <span class="password-field">
              <input v-model="resetConfirmPassword" :type="showResetConfirmPassword ? 'text' : 'password'"
                autocomplete="new-password" placeholder="再次输入新密码"
                :class="{ 'input-invalid': resetTouched.confirm && !resetConfirmValid }"
                :aria-invalid="resetTouched.confirm && !resetConfirmValid" @input="resetTouched.confirm = true" />
              <button type="button" class="password-toggle"
                :aria-label="showResetConfirmPassword ? '隐藏确认新密码' : '显示确认新密码'"
                @click="showResetConfirmPassword = !showResetConfirmPassword">{{ showResetConfirmPassword ? '隐藏' : '显示' }}</button>
            </span>
          </label>
          <small v-if="resetTouched.confirm && !resetConfirmValid" class="register-hint hint-invalid">两次输入的新密码须一致</small>
          <button class="primary wide" :disabled="loading">{{ loading ? '正在重置…' : '重置密码' }}</button>
          <button type="button" class="text-button forgot-password" @click="mode = 'login'">返回登录</button>
        </template>
      </form>
    </section>
  </div>
</template>
