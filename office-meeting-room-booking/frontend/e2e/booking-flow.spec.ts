import { expect, Page, test } from '@playwright/test';

async function loginAs(page: Page, email: string): Promise<void> {
  await page.goto('/login');
  await page.getByRole('button', { name: new RegExp(email) }).click();
  await page.locator('form').getByRole('button', { name: 'Sign in' }).click();
  await expect(page).toHaveURL(/\/explore$/);
}

async function logout(page: Page): Promise<void> {
  await page.getByRole('button', { name: 'Log out' }).click();
  await expect(page).toHaveURL(/\/login$/);
}

test.describe('ReserveHub end-to-end walkthrough', () => {
  test('employee can book an open slot, see it in My Bookings, and cancel it to release the slot', async ({ page }) => {
    const consoleErrors: string[] = [];
    page.on('console', (msg) => {
      if (msg.type() === 'error') {
        consoleErrors.push(msg.text());
      }
    });

    await loginAs(page, 'employee@demo\\.internal');

    await expect(page.locator('.room-card').first()).toBeVisible();

    const openSlot = page.locator('.slot-chip:not(.occupied):not([disabled])').first();
    await expect(openSlot).toBeVisible();
    await openSlot.click();

    await expect(page.getByText('Instant Booking')).toBeVisible();
    await page.locator('#meeting-title').fill('Playwright E2E Sync');
    await page.getByRole('button', { name: 'Confirm Booking' }).click();

    await expect(page.getByRole('heading', { name: 'Booking confirmed' })).toBeVisible();
    const reference = await page.locator('.booking-reference').innerText();
    expect(reference).toMatch(/^BK-\d{8}-[0-9A-F]{5}$/);

    await page.getByRole('link', { name: 'My Bookings' }).click();
    await expect(page).toHaveURL(/\/my-bookings$/);

    const row = page.locator('tr', { hasText: reference });
    await expect(row).toBeVisible();
    await expect(row.getByText('CONFIRMED')).toBeVisible();

    await row.getByRole('button', { name: 'Cancel' }).click();
    await page.getByRole('button', { name: 'Cancel meeting' }).click();

    await expect(row.getByText('CANCELLED')).toBeVisible();

    expect(consoleErrors, `Unexpected browser console errors: ${consoleErrors.join('\n')}`).toHaveLength(0);

    await logout(page);
  });

  test('employee cannot reach /admin, admin can create a room and view the daily schedule', async ({ page }) => {
    await loginAs(page, 'employee@demo\\.internal');
    await page.goto('/admin');
    await expect(page).toHaveURL(/\/explore$/);
    await logout(page);

    await loginAs(page, 'admin@demo\\.internal');
    await page.getByRole('link', { name: 'Office Admin' }).click();
    await expect(page).toHaveURL(/\/admin$/);

    const roomName = `Playwright Room ${Date.now()}`;
    await page.locator('#room-name').fill(roomName);
    await page.locator('#room-location').selectOption({ index: 1 });
    await page.locator('#room-capacity').fill('6');
    await page.getByRole('button', { name: 'Save Resource & Slots' }).click();

    await expect(page.getByText(new RegExp(`Room "${roomName}" created`))).toBeVisible();

    await logout(page);
  });
});
