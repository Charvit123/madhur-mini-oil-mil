# Razorpay setup — test mode (free) → live

"Free" Razorpay means **Test Mode**: full checkout, fake money, no KYC, no fees.
Going live needs business KYC and Razorpay charges a per-transaction fee
(no monthly fee at the time of writing — check razorpay.com/pricing for current rates).

## 1. Get test keys (5 minutes)

1. Sign up / log in at https://dashboard.razorpay.com
2. Make sure the **Test Mode** toggle (top of the dashboard) is on.
3. **Account & Settings → API Keys → Generate Test Key.**
4. Copy the **Key Id** (`rzp_test_…`) and **Key Secret** (shown once).

> Never paste the key secret into a chat, an issue or a commit. If you ever do,
> regenerate it in the dashboard straight away.

## 2. Put them in the backend

```bash
cd backend
cp .env.example .env        # .env is gitignored
```

Edit `backend/.env`:

```
RAZORPAY_KEY_ID=rzp_test_xxxxxxxxxxxx
RAZORPAY_KEY_SECRET=xxxxxxxxxxxxxxxxxxxxxxxx
RAZORPAY_WEBHOOK_SECRET=any-long-random-string-you-choose   # step 4
```

Until the keys are set, online payments answer with a friendly "not available"
message and COD still works.

## 3. Run everything (backend mode)

```bash
# Postgres (any one of these)
docker compose up -d db            # if you have the compose file
# or create db/user by hand: database madhur, user madhur

cd backend
export $(grep -v '^#' .env | xargs)
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev     # http://localhost:8080
```

```bash
cd web
cp .env.example .env.local
# in .env.local:
NEXT_PUBLIC_API_URL=http://localhost:8080
API_URL=http://localhost:8080
npm install && npm run dev                                 # http://localhost:3000
```

Without `NEXT_PUBLIC_API_URL` the storefront uses its built-in mock catalogue,
whose product IDs don't exist in the database — orders and admin edits won't line up.

Admin: http://localhost:3000/admin — seeded login `admin` / `admin123`
(**change this before going live**; see ADMIN_GUIDE.md).

## 4. Webhook (so orders get paid even if the customer closes the tab)

Razorpay must reach your server, so locally you need a tunnel:

```bash
ngrok http 8080        # or cloudflared tunnel --url http://localhost:8080
```

Dashboard → **Account & Settings → Webhooks → Add New Webhook**
- URL: `https://<your-tunnel>/api/payments/webhook`
- Secret: the same value as `RAZORPAY_WEBHOOK_SECRET`
- Events: `payment.captured`, `payment.failed`, `order.paid`

The webhook is optional for a first test (the browser callback marks the order
paid), but required in production.

## 5. Test the flow

Add an item → Checkout → fill the address → **Pay**. In Razorpay's test checkout use:

| Method | Details |
|---|---|
| Card (success) | `4111 1111 1111 1111`, any future expiry, any CVV, OTP `1234` if asked |
| UPI (success) | `success@razorpay` |
| UPI (failure) | `failure@razorpay` |
| Netbanking | pick any bank → "Success" |

(Razorpay can change these; the list lives at razorpay.com/docs/payments/payments/test-card-details.)

Check afterwards: the order page shows **Paid**; `/admin/payments` lists it as CAPTURED;
`/admin/inventory` stock went down; the order shows in `/admin/orders`.

## 6. Going live

1. Complete KYC in the dashboard and get the account activated.
2. Switch the toggle to **Live Mode**, generate **Live** keys (`rzp_live_…`).
3. Set the live keys as environment variables on your host (not in git),
   create the webhook again in Live Mode, and set a strong `JWT_SECRET` and
   a new admin password.

## What the backend guarantees

- Prices and totals are always recomputed on the server; the browser's numbers are only an estimate.
- A payment signature is only accepted for the exact Razorpay order created for that order.
- A failed signature changes nothing; a failed attempt doesn't cancel the order (Razorpay lets customers retry).
- Webhooks and the browser callback are idempotent — whichever lands second is a no-op.
- Unpaid online orders are cancelled and their stock released after 30 minutes.
