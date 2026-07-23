export const MINUTES_PER_DAY = 24 * 60

const LOCAL_DATE_TIME_PATTERN = /^(\d{4})-(\d{2})-(\d{2})[T ](\d{2}):(\d{2})/

/**
 * 生成用户本地日历日期。不能使用 toISOString()，因为它会先换算成 UTC，
 * 在 UTC+8 的凌晨会得到“昨天”，进而破坏“今天/明天”的任务判断。
 */
export function formatLocalDateKey(date: Date) {
  return [
    date.getFullYear(),
    String(date.getMonth() + 1).padStart(2, '0'),
    String(date.getDate()).padStart(2, '0'),
  ].join('-')
}

/**
 * 将不带时区的后端 LocalDateTime 转成相对基准日期的时间轴分钟数。
 * 例如今天 08:30 是 510，明天 08:30 是 1950。
 */
export function localDateTimeToTimelineMinute(value: string, baseDate = new Date()) {
  const match = LOCAL_DATE_TIME_PATTERN.exec(value)
  if (!match) return Number.NaN

  const [, year, month, day, hour, minute] = match
  const dateKey = `${year}-${month}-${day}`
  const dayOffset = calendarDayDistance(formatLocalDateKey(baseDate), dateKey)
  if (!Number.isFinite(dayOffset)) return Number.NaN

  return dayOffset * MINUTES_PER_DAY + Number(hour) * 60 + Number(minute)
}

function calendarDayDistance(fromDateKey: string, toDateKey: string) {
  const from = parseDateKey(fromDateKey)
  const to = parseDateKey(toDateKey)
  if (!from || !to) return Number.NaN

  // Date.UTC 只用于计算两个“日历日”的距离，不把业务时间解释成 UTC 时刻。
  const fromDay = Date.UTC(from.year, from.month - 1, from.day)
  const toDay = Date.UTC(to.year, to.month - 1, to.day)
  return Math.round((toDay - fromDay) / (24 * 60 * 60 * 1000))
}

function parseDateKey(value: string) {
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(value)
  if (!match) return null
  return { year: Number(match[1]), month: Number(match[2]), day: Number(match[3]) }
}
