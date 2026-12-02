/**
 * UI 冒烟测试：用真实浏览器把「上传存证 → 查证」走一遍，防止页面点了才报错。
 *
 * 运行：node scripts/ui-test.mjs
 * 前置：后端 8080、指纹服务 8100、前端 5173 都在跑
 */
import puppeteer from 'puppeteer-core'

const EDGE = 'C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe'
const BASE = 'http://localhost:5173'
const IMG = 'C:/workspace/ai-trust/期末作业/原型/图6_原型2_查证页.png'

const log = (...a) => console.log(...a)

const browser = await puppeteer.launch({
  executablePath: EDGE,
  headless: 'new',
  args: ['--disable-gpu', '--hide-scrollbars']
})

try {
  const page = await browser.newPage()
  await page.setViewport({ width: 1280, height: 900 })
  page.setDefaultTimeout(120000)

  // ---------- 1. 存证 ----------
  await page.goto(`${BASE}/#upload`, { waitUntil: 'networkidle2' })
  const input = await page.$('input[type=file]')
  if (!input) throw new Error('页面上找不到上传框')
  await input.uploadFile(IMG)

  await page.waitForFunction(() => !!document.querySelector('img[alt="预览"]'), { timeout: 10000 })
  log('[1] 文件已选中，出现预览')

  await page.evaluate(() => {
    const b = [...document.querySelectorAll('button')].find((x) => x.textContent.includes('开始存证'))
    b.click()
  })
  log('[2] 已点击「开始存证」，等待结果…')

  await page.waitForFunction(
    () => /存证成功|已存证过/.test(document.body.innerText),
    { timeout: 120000 }
  )

  const uploadText = await page.evaluate(() => {
    const card = document.querySelector('.result')
    return card ? card.innerText.replace(/\n{2,}/g, '\n') : '(未找到结果卡)'
  })
  log('[3] 存证结果：\n' + uploadText.split('\n').map((l) => '    ' + l).join('\n'))
  await page.screenshot({ path: 'shot_upload_result.png' })

  // ---------- 2. 查证 ----------
  await page.evaluate(() => {
    const t = [...document.querySelectorAll('button.tab')].find((x) => x.textContent.includes('内容查证'))
    t.click()
  })
  await page.waitForFunction(
    () => [...document.querySelectorAll('button')].some((x) => x.textContent.includes('开始查证')),
    { timeout: 15000 }
  )
  const input2 = await page.$('input[type=file]')
  await input2.uploadFile(IMG)
  await page.waitForFunction(() => !!document.querySelector('img[alt="预览"]'), { timeout: 10000 })
  await page.evaluate(() => {
    const b = [...document.querySelectorAll('button')].find((x) => x.textContent.includes('开始查证'))
    b.click()
  })
  await page.waitForFunction(
    () => /已存证|未存证/.test(document.body.innerText),
    { timeout: 120000 }
  )

  const verifyText = await page.evaluate(() => {
    const card = document.querySelectorAll('.card')[1]
    return card ? card.innerText.replace(/\n{2,}/g, '\n') : '(未找到结果卡)'
  })
  log('[4] 查证结果：\n' + verifyText.split('\n').map((l) => '    ' + l).join('\n'))
  await page.screenshot({ path: 'shot_verify_result.png' })

  // ---------- 3. 列表 + 对账 ----------
  await page.evaluate(() => {
    const t = [...document.querySelectorAll('button.tab')].find((x) => x.textContent.includes('存证记录'))
    t.click()
  })
  await page.waitForFunction(() => document.querySelectorAll('tbody tr').length > 0, { timeout: 30000 })
  const rows = await page.$$eval('tbody tr', (trs) => trs.length)
  log(`[5] 列表渲染 ${rows} 行`)
  await page.evaluate(() => {
    const b = [...document.querySelectorAll('button')].find((x) => x.textContent.includes('与链对账'))
    b.click()
  })
  await page.waitForFunction(() => document.body.innerText.includes('库链一致') ||
    document.body.innerText.includes('不一致'), { timeout: 120000 })
  const rep = await page.evaluate(() => document.querySelector('.report').innerText.replace(/\n{2,}/g, '\n'))
  log('[6] 对账结果：\n' + rep.split('\n').map((l) => '    ' + l).join('\n'))
  await page.screenshot({ path: 'shot_list_result.png' })

  log('\n全部通过')
} finally {
  await browser.close()
}
