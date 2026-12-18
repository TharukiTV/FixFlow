import {test, expect} from '@playwright/test'

const userProfile = {
  id: 'oidc-subject-1',
  displayName: 'Test User',
  email: 'test@example.test',
  roles: ['USER'],
  name: 'Test User',
  role: 'USER',
}

test('OIDC sign in, retain session, local sign out, and expire session', async({page})=>{
  let signedIn = false
  let expireTickets = false
  await page.route('**/api/auth/me', route =>
    route.fulfill(signedIn ? {json:userProfile} : {status:401}))
  await page.route('**/api/auth/csrf', route =>
    route.fulfill({json:{headerName:'X-CSRF-TOKEN',token:'test-token'}}))
  await page.route('**/api/auth/logout', route => {
    signedIn = false
    return route.fulfill({status:204})
  })
  await page.route('http://localhost:8080/oauth2/authorization/asgardeo', route => {
    signedIn = true
    return route.fulfill({status:302,headers:{location:'http://localhost:5173/'}})
  })
  await page.route('**/api/incidents**', route =>
    route.fulfill(expireTickets ? {status:401} : {json:[]}))

  await page.goto('/')
  await expect(page.getByRole('heading',{name:'Welcome back'})).toBeVisible()
  await expect(page.getByText('Sign in to view your issues.')).toBeVisible()
  await page.getByRole('button',{name:'Sign in'}).click()
  await expect(page).toHaveURL(/\/dashboard\/user$/)
  await expect(page.getByText('Test User',{exact:true})).toBeVisible()
  await page.reload()
  await expect(page.getByRole('button',{name:'Sign out'})).toBeVisible()
  await page.getByRole('button',{name:'Sign out'}).click()
  await expect(page.getByRole('button',{name:'Sign in'})).toBeVisible()

  await page.getByRole('button',{name:'Sign in'}).click()
  await expect(page).toHaveURL(/\/dashboard\/user$/)
  await expect(page.getByRole('button',{name:'Refresh'})).toBeEnabled()
  expireTickets = true
  await page.getByRole('button',{name:'Refresh'}).click()
  await expect(page.getByRole('button',{name:'Sign in'})).toBeVisible()
  await expect(page.getByRole('alert')).toContainText('session expired')
})

test('shows a useful provider role error without exposing provider details', async({page})=>{
  await page.route('**/api/auth/me', route => route.fulfill({status:401}))
  await page.goto('/?authError=no_role_assigned')
  await expect(page.getByRole('alert')).toHaveText(
    'Your account does not have a FixFlow role yet. Contact an administrator.')
})

test('protects role-specific dashboards in the frontend', async({page})=>{
  await page.route('**/api/auth/me', route => route.fulfill({json:{
    ...userProfile,
    roles:['ADMIN'],
    role:'ADMIN',
  }}))
  await page.goto('/dashboard/user')
  await expect(page.getByRole('heading',{name:'Not authorised'})).toBeVisible()
})
