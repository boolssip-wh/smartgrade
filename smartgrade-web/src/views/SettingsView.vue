<script setup>
import { computed, onMounted, onBeforeUnmount, reactive, ref } from 'vue'
import { api, friendlyErrorMessage, guarded } from '../api.js'
import { EMAIL_HINT, isValidEmail } from '../email.js'
import { session, notify } from '../session.js'

const profile = reactive({
  tone: 'NEUTRAL',
  lengthMode: 'MEDIUM',
  openingStyle: 'DIRECT',
  commonPhrases: ['继续保持'],
  bannedPhrases: ['你太差了'],
})
const notifications = ref([])
const unreadCount = ref(0)
const smsDeliveries = ref([])
const sms = reactive({
  boundEmail: '',
  maskedPhone: '',
  newEmail: '',
  emailCode: '',
  demoCode: '',
  sendingEmailCode: false,
  changingEmail: false,
  emailCooldown: 0,
  bound: false,
  enabled: true,
  updatedAt: '',
  saving: false,
  toggling: false,
  testing: false,
})
const newEmailValid = computed(() => isValidEmail(sms.newEmail))
let streamController
let notificationTimer
let reconnectTimer
let emailCooldownTimer
let active = true

async function connectNotifications() {
  streamController = new AbortController()
  try {
    const response = await fetch('/api/notifications/stream', {
      headers: { Authorization: `Bearer ${session.token}`, Accept: 'text/event-stream' },
      signal: streamController.signal,
    })
    if (!response.ok || !response.body) throw new Error('通知流暂不可用')
    const reader = response.body.getReader()
    const decoder = new TextDecoder()
    let buffer = ''
    while (active) {
      const { value, done } = await reader.read()
      if (done) break
      buffer += decoder.decode(value, { stream: true }).replace(/\r\n/g, '\n')
      let boundary
      while ((boundary = buffer.indexOf('\n\n')) >= 0) {
        const message = buffer.slice(0, boundary)
        buffer = buffer.slice(boundary + 2)
        if (message.split('\n').some((line) => line.startsWith('data:'))) await loadNotifications()
      }
    }
  } catch (error) {
    if (error.name === 'AbortError') return
  }
  if (active) reconnectTimer = window.setTimeout(connectNotifications, 5000)
}

async function loadProfile() {
  const data = await api('/api/teachers/me/comment-profile')
  Object.assign(profile, {
    tone: data.tone,
    lengthMode: data.lengthMode,
    openingStyle: data.openingStyle,
    commonPhrases: data.commonPhrases || [],
    bannedPhrases: data.bannedPhrases || [],
  })
}

async function saveProfile() {
  await guarded(
    () => api('/api/teachers/me/comment-profile', {
      method: 'PUT',
      body: {
        ...profile,
        commonPhrases: phrases(profile.commonPhrases),
        bannedPhrases: phrases(profile.bannedPhrases),
      },
    }),
    '个性化评语偏好已更新',
  )
}

function phrases(value) {
  return [...new Set((Array.isArray(value) ? value : value.split('|')).map((text) => text.trim()).filter(Boolean))]
}

async function loadNotifications() {
  const data = await api('/api/notifications?page=1&size=20')
  notifications.value = data.items
  unreadCount.value = data.unreadCount
}

async function loadNotificationChannel() {
  const data = await api('/api/teachers/me/notification-channel')
  sms.bound = Boolean(data.bound)
  sms.boundEmail = data.email || ''
  sms.maskedPhone = data.maskedPhone || ''
  // 未绑定时展示“绑定后默认开启”；已绑定时以后端保存的手动开关状态为准。
  sms.enabled = data.bound ? Boolean(data.enabled) : true
  sms.updatedAt = data.updatedAt || ''
}

async function sendEmailCode() {
  if (!newEmailValid.value) {
    notify(EMAIL_HINT, true)
    return
  }
  sms.sendingEmailCode = true
  try {
    const data = await api('/api/teachers/me/email/code', {
      method: 'POST',
      body: { email: sms.newEmail },
    })
    sms.demoCode = data.demoCode || ''
    sms.emailCooldown = 60
    window.clearInterval(emailCooldownTimer)
    emailCooldownTimer = window.setInterval(() => {
      sms.emailCooldown -= 1
      if (sms.emailCooldown <= 0) window.clearInterval(emailCooldownTimer)
    }, 1000)
    notify(data.demoCode ? `模拟邮箱验证码：${data.demoCode}` : '验证码请求已提交，请查收 QQ 邮箱；若未收到，请检查垃圾箱或广告邮件。')
  } catch (error) {
    notify(friendlyErrorMessage(error), true)
  } finally {
    sms.sendingEmailCode = false
  }
}

async function changeEmail() {
  if (!newEmailValid.value || !/^\d{6}$/.test(sms.emailCode.trim())) {
    notify('请填写正确的新邮箱和6位验证码', true)
    return
  }
  sms.changingEmail = true
  try {
    const data = await api('/api/teachers/me/email', {
      method: 'PUT',
      body: { email: sms.newEmail, code: sms.emailCode },
    })
    sms.bound = Boolean(data.bound)
    sms.boundEmail = data.email || ''
    sms.maskedPhone = data.maskedPhone || ''
    sms.enabled = Boolean(data.enabled)
    sms.updatedAt = data.updatedAt || ''
    sms.newEmail = ''
    sms.emailCode = ''
    sms.demoCode = ''
    notify('绑定邮箱已更新，并默认开启任务提醒')
  } catch (error) {
    notify(friendlyErrorMessage(error), true)
  } finally {
    sms.changingEmail = false
  }
}

async function toggleNotificationEnabled() {
  if (!sms.bound || sms.toggling) return
  const nextEnabled = !sms.enabled
  sms.toggling = true
  try {
    const data = await guarded(
      () => api('/api/teachers/me/notification-channel/enabled', {
        method: 'PUT',
        body: { enabled: nextEnabled },
      }),
      nextEnabled ? '任务邮件提醒已开启' : '任务邮件提醒已关闭',
    )
    sms.enabled = Boolean(data.enabled)
    sms.updatedAt = data.updatedAt || ''
  } catch { /* guarded already displayed the failure */ }
  finally { sms.toggling = false }
}

async function loadSmsDeliveries() {
  smsDeliveries.value = await api('/api/notifications/sms-deliveries')
}

function emailEventLabel(type) {
  return {
    'grading.started': '识别开始',
    'grading.completed': '识别结束',
    'grading.failed': '识别结束（需处理）',
    'review.completed': '复核完成',
    'sms.test': '通道测试',
  }[type] || '任务提醒'
}

async function testSms() {
  if (sms.testing) return
  sms.testing = true
  try {
    const delivery = await guarded(
      () => api('/api/notifications/test', { method: 'POST' }),
      '测试提醒已写入发送记录',
    )
    if (delivery?.status === 'MOCKED') {
      notify(`仅生成模拟邮件记录，目标 ${delivery.targetMasked}；未实际发送`)
    }
    await loadSmsDeliveries()
  } catch { /* guarded already displayed the failure */ }
  finally { sms.testing = false }
}

async function markRead(item) {
  if (item.readAt) return
  await api(`/api/notifications/${item.notificationId}/read`, { method: 'PUT' })
  await loadNotifications()
}

onMounted(() => {
  loadProfile().catch((error) => notify(friendlyErrorMessage(error), true))
  loadNotifications().catch((error) => notify(friendlyErrorMessage(error), true))
  loadNotificationChannel().catch((error) => notify(friendlyErrorMessage(error), true))
  loadSmsDeliveries().catch((error) => notify(friendlyErrorMessage(error), true))
  connectNotifications()
  notificationTimer = window.setInterval(() => loadNotifications().catch(() => {}), 5000)
})

onBeforeUnmount(() => {
  active = false
  streamController?.abort()
  window.clearInterval(notificationTimer)
  window.clearTimeout(reconnectTimer)
  window.clearInterval(emailCooldownTimer)
})
</script>

<template>
  <div class="settings-grid">
    <section class="panel">
      <div class="panel-head">
        <div><p class="eyebrow">COMMENT PROFILE</p><h2>我的评语偏好</h2></div>
      </div>
      <p class="muted">草稿生成会读取这些偏好；最终文字仍由教师确认。</p>
      <div class="form-grid">
        <label>语气<select v-model="profile.tone"><option value="NEUTRAL">中性</option><option value="ENCOURAGING">鼓励</option><option value="STRICT">严格</option></select></label>
        <label>长度<select v-model="profile.lengthMode"><option value="SHORT">简短</option><option value="MEDIUM">适中</option><option value="LONG">详细</option></select></label>
        <label>开头方式<select v-model="profile.openingStyle"><option value="DIRECT">直接说明</option><option value="PRAISE_FIRST">肯定优先</option><option value="QUESTION">问题引导</option></select></label>
        <label>常用表达<input v-model="profile.commonPhrases" placeholder="多个表达用 | 分隔" /></label>
        <label class="span-2">禁用表达<input v-model="profile.bannedPhrases" placeholder="多个表达用 | 分隔" /></label>
      </div>
      <button class="primary" @click="saveProfile">保存偏好</button>
    </section>

    <div class="column">
      <section class="panel sms-channel-card">
        <div class="panel-head">
          <div><p class="eyebrow">邮箱提醒</p><h2>邮箱任务提醒</h2></div>
          <span class="state-tag" :class="sms.bound && sms.enabled ? 'success' : 'warning'">
            {{ sms.bound && sms.enabled ? '已开启' : '未开启' }}
          </span>
        </div>
        <p class="muted">
          绑定邮箱后默认开启提醒，之后可以随时手动关闭。系统会在识别开始、识别结束
          （包括需要人工处理的结束）和整批复核全部完成时发送简短邮件。
        </p>
        <div class="sms-binding-summary">
          <span>绑定邮箱</span>
          <b>{{ sms.boundEmail || '尚未绑定' }}</b>
        </div>
        <div class="form-grid sms-form-grid">
          <label>
            新绑定邮箱
            <input v-model="sms.newEmail" type="email" maxlength="254"
              :class="{ 'input-invalid': sms.newEmail && !newEmailValid }"
              :aria-invalid="Boolean(sms.newEmail) && !newEmailValid"
              placeholder="name@qq.com" />
            <small :class="['register-hint', { 'hint-invalid': sms.newEmail && !newEmailValid }]">{{ EMAIL_HINT }}</small>
          </label>
          <div class="toggle-setting">
            <span class="toggle-title">任务邮件提醒</span>
            <div class="toggle-control-row">
              <button
                type="button"
                class="sms-switch"
                :class="{ on: sms.enabled, locked: !sms.bound }"
                role="switch"
                :aria-checked="sms.enabled"
                :aria-label="sms.enabled ? '关闭任务邮件提醒' : '开启任务邮件提醒'"
                :disabled="!sms.bound || sms.toggling"
                @click="toggleNotificationEnabled"
              >
                <span class="sms-switch-thumb"></span>
              </button>
              <span>{{ sms.enabled ? '已开启' : '已关闭' }}</span>
            </div>
            <small>{{ !sms.bound ? '绑定邮箱后自动开启，之后可手动关闭' : (sms.enabled ? '点击开关可手动关闭' : '点击开关可重新开启') }}</small>
          </div>
        </div>
        <div class="verification-row email-change-row">
          <label>
            新邮箱验证码
            <input v-model="sms.emailCode" inputmode="numeric" maxlength="6" placeholder="6位数字" />
          </label>
          <button type="button" class="secondary verification-button"
            :disabled="sms.sendingEmailCode || sms.emailCooldown > 0 || !newEmailValid"
            @click="sendEmailCode">
            {{ sms.sendingEmailCode ? '发送中…' : sms.emailCooldown > 0 ? `${sms.emailCooldown}秒后重发` : '获取验证码' }}
          </button>
        </div>
        <p v-if="sms.demoCode" class="demo-code">当前为模拟邮箱，验证码：{{ sms.demoCode }}</p>
        <div class="action-row">
          <button class="primary"
            :disabled="sms.changingEmail || !newEmailValid || !/^\d{6}$/.test(sms.emailCode.trim())"
            @click="changeEmail">
            {{ sms.changingEmail ? '正在验证…' : (sms.bound ? '确认更换绑定邮箱' : '绑定邮箱并开启通知') }}
          </button>
          <button class="secondary" :disabled="sms.testing || !sms.bound || !sms.enabled" @click="testSms">
            {{ sms.testing ? '正在发送…' : '发送测试提醒' }}
          </button>
        </div>
        <p class="sms-provider-note">
          每次发送都会在下方记录“已发送、模拟记录或失败”。如果显示模拟或失败，请检查通知服务的邮箱配置；
          当前绑定邮箱在页面完整展示，发送记录中的收件地址仍脱敏。
        </p>
        <div v-if="smsDeliveries.length" class="sms-delivery-list">
          <article v-for="item in smsDeliveries.slice(0, 5)" :key="item.deliveryId">
            <span>
              <b>{{ emailEventLabel(item.eventType) }}</b>
              <small>{{ item.targetMasked }} · {{ item.status === 'SENT' ? '已发送' : item.status === 'MOCKED' ? '模拟记录' : '发送失败' }}</small>
            </span>
            <time>{{ new Date(item.createdAt).toLocaleString('zh-CN') }}</time>
          </article>
          <p v-if="smsDeliveries[0].status === 'SENT'" class="email-reminder">最新邮件提醒已发送，请到邮箱查看；详细通知请查看下方“站内任务通知”。</p>
          <p v-else-if="smsDeliveries[0].status === 'MOCKED'" class="email-reminder">当前仅记录模拟提醒，没有实际发送邮件。</p>
          <p v-else class="email-reminder">邮件发送失败，请检查 SMTP 配置和发送记录。</p>
        </div>
      </section>

      <section class="panel">
        <div class="panel-head">
          <div><p class="eyebrow">站内通知</p><h2>站内任务通知</h2></div>
          <span class="count-pill">{{ unreadCount }} 条未读</span>
        </div>
        <div class="notification-list">
          <button
            v-for="item in notifications"
            :key="item.notificationId"
            class="notification-item"
            :class="{ unread: !item.readAt }"
            @click="markRead(item)"
          >
            <span class="notice-dot"></span>
            <span>
              <b>{{ item.title }}</b>
              <small>{{ item.content }}</small>
            </span>
          </button>
          <p v-if="!notifications.length" class="empty-state">暂无通知。</p>
        </div>
      </section>
    </div>
  </div>
</template>
