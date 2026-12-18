import { test, expect, type Page, type Request } from '@playwright/test'

const url = 'https://i.pximg.net/img-master/art_p0_master1200.jpg'
const work = {
  id: '17', userId: '4', userName: 'Artist', title: 'Waterfall', width: 800, height: 1000,
  url, tags: ['nature'], bookmarkData: null, pageCount: 2, illustType: 0, xRestrict: 0,
}
const detail = {
  ...work, tags: { tags: [{ tag: 'nature' }] }, description: 'Hello<br>world', likeData: false,
  urls: { regular: url, original: url }, likeCount: 2, bookmarkCount: 5, viewCount: 60,
}
const token = (id: string, value: string) => {
  const state = { api: { token: value }, userData: { self: { id } } }
  const props = { pageProps: { serverSerializedPreloadedState: JSON.stringify(state) } }
  return `<script type="application/json" id="__NEXT_DATA__">${JSON.stringify({ props })}</script>`
}

async function setup(page: Page, signed = true) {
  const posts: Request[] = []
  const images: Request[] = []
  const reads: string[] = []
  const errors: string[] = []
  page.on('pageerror', e => errors.push(e.message))
  if (signed) await page.addInitScript(() => {
    if (!localStorage.getItem('proxy_base_url')) localStorage.setItem('pixmix_secure.phpsessid', '123_test')
  })
  await page.route('**/img/**', route => {
    images.push(route.request())
    return route.fulfill({ contentType: 'image/png', body: Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M/wHwAF/gL+XwqTxQAAAABJRU5ErkJggg==', 'base64') })
  })
  await page.route('**/pixiv/**', route => {
    const req = route.request()
    const { pathname: path } = new URL(req.url())
    const body = (body: unknown) => route.fulfill({ json: { error: false, body } })
    if (req.method() === 'POST') {
      posts.push(req)
      if (path.endsWith('/like')) return body({ is_liked: true })
      if (path.endsWith('/delete')) return body([])
      return body({ last_bookmark_id: '41234567890' })
    }
    reads.push(req.url())
    if (path.includes('/en/')) return route.fulfill({ body: token('123', 'demo') })
    if (path.endsWith('/ranking.php')) return route.fulfill({ json: { contents: [
      { ...work, illust_id: 17, user_id: 4, user_name: 'Artist', illust_page_count: '2', illust_type: '0', rank: 1 },
    ], next: false } })
    if (path.endsWith('/recommend/init')) return body({ illusts: [] })
    if (path.endsWith('/pages')) return body([detail, detail])
    if (path.endsWith('/illust/17')) return body(detail)
    if (path.endsWith('/discovery/artworks')) return body({ thumbnails: { illust: [work, work] } })
    if (path.includes('/search/artworks/')) return body({ illustManga: { data: [work], total: 1 } })
    if (path.endsWith('/bookmarks')) return body({ total: 1, works: [{ ...work, bookmarkData: { id: '12345', private: true } }] })
    return route.fulfill({ status: 404 })
  })
  return { posts, images, reads, errors }
}

test('heart matches the browser request, keeps session off images and deletes by form ID', async ({ page }) => {
  const { posts, images, errors } = await setup(page)
  await page.goto('/')
  await expect(page.locator('article')).toHaveCount(1)
  await page.locator('.heart').dblclick()
  await expect(page.locator('.heart')).toHaveAttribute('aria-pressed', 'true')
  expect(posts).toHaveLength(1)
  expect(posts[0].url()).toContain('/ajax/illusts/bookmarks/add')
  expect(posts[0].postDataJSON()).toEqual({ illust_id: '17', restrict: 0, comment: '', tags: [] })
  expect(posts[0].headers()['x-csrf-token']).toBe('demo')
  expect(posts[0].headers()['x-pixmix-cookie']).toBe('PHPSESSID=123_test')
  expect(images.length).toBeGreaterThan(0)
  for (const image of images) {
    expect(image.headers()['x-pixmix-cookie']).toBeUndefined()
    expect(image.headers()['x-csrf-token']).toBeUndefined()
  }
  if (!(await page.locator('dialog').count())) await page.locator('.heart').click()
  await page.getByText('Удалить из закладок pixiv').click()
  await expect(page.locator('.heart')).toHaveAttribute('aria-pressed', 'false')
  expect(posts[1].postData()).toBe('bookmark_id=41234567890')
  expect(posts[1].headers()['content-type']).toContain('application/x-www-form-urlencoded')
  expect(errors).toEqual([])
})

test('Discovery keeps recommendations in place when changing the layout or theme', async ({ page }) => {
  const { reads, errors } = await setup(page)
  await page.goto('/')
  await expect(page.getByRole('heading', { name: 'Для вас' })).toBeVisible()
  await expect(page.locator('.gallery.Masonry .cover')).toHaveCount(1)
  const options = page.getByRole('button', { name: 'Вид ленты и фильтры' })
  await options.click()
  await page.getByRole('button', { name: 'Сетка', exact: true }).click()
  await expect(options).toHaveAttribute('aria-expanded', 'false')
  await expect(page.locator('.gallery.Grid .cover')).toHaveAccessibleName('Waterfall')
  await options.click()
  await page.keyboard.press('Escape')
  await expect(options).toBeFocused()
  await expect(options).toHaveAttribute('aria-expanded', 'false')
  await page.getByRole('button', { name: 'Включить светлую тему' }).click()
  await expect(page.locator('html')).toHaveAttribute('data-theme', 'Light')
  expect(reads.some(url => url.includes('ranking.php'))).toBeFalsy()
  await page.reload()
  await expect(page.locator('html')).toHaveAttribute('data-theme', 'Light')
  await expect(page.locator('.gallery.Grid .cover')).toHaveAccessibleName('Waterfall')
  await page.setViewportSize({ width: 320, height: 640 })
  await expect(page.getByRole('group', { name: 'Возраст' })).toBeInViewport()
  await expect(page.locator('.gallery.Grid .cover')).toBeInViewport()
  await options.click()
  await expect(page.getByRole('button', { name: 'Мозаика' })).toBeInViewport({ ratio: 1 })
  expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBe(320)
  expect(errors).toEqual([])
})

test('mobile Discovery returns to the same artwork after details and tab switches', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 })
  const { errors } = await setup(page)
  const illust = Array.from({ length: 60 }, (_, i) => ({
    ...work, id: String(i + 1), title: i === 16 ? work.title : `Work ${i + 1}`,
  }))
  let requests = 0
  await page.route('**/discovery/artworks?**', route => {
    requests++
    return route.fulfill({ json: { error: false, body: { thumbnails: { illust } } } })
  })
  await page.goto('/')
  const art = page.getByRole('button', { name: work.title, exact: true })
  await art.scrollIntoViewIfNeeded()
  await expect(page.getByRole('banner')).not.toBeInViewport()
  const top = () => art.evaluate(el => el.getBoundingClientRect().top)
  const position = await top()
  await art.click()
  await expect(page.getByRole('heading', { name: work.title })).toBeVisible()
  await page.getByRole('button', { name: 'Закрыть' }).click()
  await expect.poll(top).toBeCloseTo(position, 0)
  await page.getByRole('button', { name: 'История' }).click()
  await expect(page.getByRole('heading', { name: 'История' })).toBeVisible()
  await page.getByRole('button', { name: 'Лента', exact: true }).click()
  await expect(page.getByRole('heading', { name: 'Для вас' })).toBeVisible()
  await expect.poll(top).toBeCloseTo(position, 0)
  await page.mouse.wheel(0, -160)
  await expect(page.getByRole('banner')).toBeInViewport({ ratio: 1 })
  expect(requests).toBe(1)
  expect(errors).toEqual([])
})

test('Discovery enforces all three age modes even if pixiv ignores mode', async ({ page }) => {
  await setup(page)
  await page.setViewportSize({ width: 360, height: 760 })
  const requests: string[] = []
  await page.route('**/pixiv/ajax/discovery/artworks?*', route => {
    requests.push(new URL(route.request().url()).searchParams.get('mode')!)
    const illust = [work, { ...work, id: '18', xRestrict: 1 }, { ...work, id: '19', xRestrict: 2 }]
    return route.fulfill({ json: { error: false, body: { thumbnails: { illust } } } })
  })
  await page.goto('/')
  const articles = page.locator('article')
  const age = page.getByRole('group', { name: 'Возраст' })
  await expect(articles).toHaveCount(1)
  await expect(age.getByText('Без 18+')).toHaveAttribute('aria-pressed', 'true')
  await age.getByText('Все вместе').click()
  await expect(articles).toHaveCount(3)
  await age.getByText('Только 18+').click()
  await expect(articles).toHaveCount(2)
  expect([...new Set(requests)]).toEqual(['safe', 'all', 'r18'])
  expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(360)
})

test('Discovery explains a restricted result and stops paging', async ({ page }) => {
  const { reads } = await setup(page)
  await page.goto('/')
  await page.getByText('Только 18+').click()
  await expect(page.getByText('Pixiv не вернул работ 18+')).toBeVisible()
  await expect(page.locator('article')).toHaveCount(0)
  expect(reads.filter(r => r.includes('mode=r18'))).toHaveLength(1)
})

test('anonymous feed, legacy collections and local folder changes survive reload', async ({ page }) => {
  const { posts, reads } = await setup(page, false)
  await page.addInitScript(() => localStorage.setItem('local_bookmarks_v1', JSON.stringify({
    folders: [{ id: 'f1', name: 'Old' }], items: { '17': ['f1'] },
    saved: { '17': { id: '17', thumbnailUrl: 'https://i.pximg.net/art.jpg', authorId: '4', authorName: 'Artist',
      title: 'Waterfall', kind: 'Illust', xRestrict: 'Safe', width: 800, height: 1000, pageCount: 2 } },
  })))
  await page.goto('/')
  await page.getByRole('button', { name: 'Войти для доступа к фильтру 18+' }).click()
  await expect(page.getByLabel('PHPSESSID')).toBeVisible()
  await expect(page.getByRole('heading', { name: 'Ваша лента pixiv' })).toBeVisible()
  await expect(page.getByRole('dialog').locator('img')).toHaveCount(0)
  await page.getByText('Где найти PHPSESSID?').click()
  await expect(page.getByRole('link', { name: 'pixiv.net' })).toBeVisible()
  await page.keyboard.press('Escape')
  await page.locator('article .heart').click()
  await expect(page.getByLabel('PHPSESSID')).toBeVisible()
  await page.keyboard.press('Escape')
  expect(reads.some(url => url.includes('discovery'))).toBeFalsy()
  await page.getByRole('button', { name: 'Закладки', exact: true }).click()
  await page.getByText('Old').click()
  await page.locator('.folder').click()
  await page.getByLabel('Новая коллекция').fill('Landscapes')
  await page.getByText('Сохранить', { exact: true }).click()
  await page.reload()
  await page.getByText('Landscapes').click()
  await expect(page.locator('article')).toHaveCount(1)
  expect(posts).toHaveLength(0)
})

test('details, page navigation, separate like, history and tag search on mobile', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 })
  const { posts, reads, errors } = await setup(page)
  await page.goto('/')
  await page.locator('.media .next').click()
  await page.locator('.cover').click()
  await expect(page.locator('.stage .pages')).toHaveText('2 / 2')
  await page.keyboard.press('ArrowLeft')
  await expect(page.locator('.stage .pages')).toHaveText('2')
  await page.getByText('Нравится').click()
  await expect(page.getByText('Вы оценили работу')).toBeDisabled()
  expect(posts).toHaveLength(1)
  expect(posts[0].url()).toContain('/ajax/illusts/like')
  await page.getByText('#nature').click()
  await expect(page.locator('h1')).toHaveText('#nature')
  await expect(page.locator('article')).toHaveCount(1)
  expect(reads.some(url => url.includes('search/artworks/nature'))).toBeTruthy()
  await page.getByText('История', { exact: true }).click()
  await expect(page.locator('article')).toHaveCount(1)
  expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBe(390)
  expect(errors).toEqual([])
})

test('CSRF rejection refreshes once, a lost response never replays automatically', async ({ page }) => {
  const { reads } = await setup(page)
  let attempts = 0
  await page.route('**/bookmarks/add', route => {
    attempts++
    return attempts === 1 ? route.fulfill({ status: 419 }) : route.abort()
  })
  await page.goto('/')
  await page.locator('.heart').click()
  await expect(page.getByRole('status')).toContainText('Нет соединения')
  await expect(page.locator('.heart')).toHaveAttribute('aria-pressed', 'false')
  expect(attempts).toBe(2)
  expect(reads.filter(r => r.includes('/en/users/'))).toHaveLength(2)
})

test('login checks account ownership and private bookmarks retain their ID', async ({ page }) => {
  const { posts } = await setup(page, false)
  await page.goto('/')
  await page.getByLabel('Войти', { exact: true }).click()
  await page.getByLabel('PHPSESSID').fill('456_bad')
  await page.locator('dialog .primary').click()
  await expect(page.getByRole('alert')).toContainText('недействительна')
  await page.getByLabel('PHPSESSID').fill('123_test')
  await page.locator('dialog .primary').click()
  await expect(page.getByLabel('Аккаунт')).toBeVisible()
  await page.getByRole('button', { name: 'Закладки', exact: true }).click()
  await page.getByText('Приватные').click()
  await page.locator('article .heart').click()
  await expect(page.locator('dialog')).toContainText('Приватная')
  expect(posts).toHaveLength(0)
})

test('private sync includes chosen tags and multipage ZIP is downloadable', async ({ page }) => {
  const { posts } = await setup(page)
  await page.goto('/')
  await page.locator('.folder').click()
  await page.getByLabel('Новая коллекция').fill('Art')
  await page.getByLabel('Также в закладки pixiv').check()
  await page.getByLabel('Приватная закладка').check()
  await page.getByText('Сохранить', { exact: true }).click()
  await expect(page.locator('.heart')).toHaveAttribute('aria-pressed', 'true')
  expect(posts[0].postDataJSON()).toMatchObject({ restrict: 1, tags: ['Art'] })
  await page.locator('.save-file').click()
  await page.getByLabel('Страницы').selectOption('all')
  const download = page.waitForEvent('download')
  await page.locator('.sheet .primary').click()
  expect((await download).suggestedFilename()).toBe('17.zip')
})

test('masked saved work keeps its place without loading the restricted image', async ({ page }) => {
  const { images } = await setup(page)
  await page.route('**/illusts/bookmarks?**', route => route.fulfill({ json: { body: {
    total: 1, works: [{ ...work, isMasked: true, url: 'https://i.pximg.net/hidden.jpg', bookmarkData: { id: '98', private: false } }],
  } } }))
  await page.goto('/#tab=saved')
  await page.getByText('На pixiv', { exact: true }).click()
  await expect(page.getByText('Скрыто на pixiv')).toBeVisible()
  expect(images.some(request => request.url().includes('hidden'))).toBeFalsy()
})

test('switching proxies never carries an old session into a new origin', async ({ page }) => {
  await setup(page)
  await page.goto('/')
  await page.getByLabel('Настройки', { exact: true }).click()
  await page.getByLabel('Адрес прокси').fill('http://proxy.example')
  await page.getByText('Сохранить', { exact: true }).click()
  await expect(page.getByRole('alert')).toContainText('HTTPS')
  const outgoing: Request[] = []
  await page.route('https://proxy.example/**', route => {
    outgoing.push(route.request())
    return route.fulfill({ json: { contents: [], next: false } })
  })
  await page.getByLabel('Адрес прокси').fill('https://proxy.example')
  await page.getByText('Сохранить', { exact: true }).click()
  await expect.poll(() => outgoing.length).toBeGreaterThan(0)
  expect(outgoing[0].headers()['x-pixmix-cookie']).toBeUndefined()
})
