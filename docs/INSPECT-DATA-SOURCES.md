# MetaDetect Inspect: supported data sources

## Scope

Inspect accepts TXT, CSV, and JSON reports that the user is authorized to process. It preserves the source summary separately from the individual phone-number rows. A summary count is not treated as proof that every item is present in the accompanying list.

For live business data, use Meta's official WhatsApp Business Platform APIs from a trusted backend. Do not put Meta access tokens in the Android APK or browser assets.

## Official WhatsApp Business Platform data

The WhatsApp Business Platform Cloud API requires a Meta business portfolio, a WhatsApp Business Account (WABA), and a business phone number. The documented permissions include `whatsapp_business_management` and `whatsapp_business_messaging`.

For a WABA the application manages, the phone-numbers edge returns the numbers associated with that WABA, including fields such as:

- `id` (Phone Number ID)
- `display_phone_number`
- `verified_name`
- `quality_rating`

For a business phone number ID, the `/{Phone-Number-ID}/whatsapp_business_profile` endpoint can return its business profile fields, including available values such as:

- `about`
- `address`
- `description`
- `vertical`
- `email`
- `websites`
- `profile_picture_handle`

References:

- https://developers.facebook.com/docs/whatsapp/cloud-api/overview
- https://developers.facebook.com/docs/graph-api/reference/whats-app-business-account/phone_numbers
- https://developers.facebook.com/docs/graph-api/reference/whats-app-business-account-to-number-current-status/whatsapp_business_profile/
- https://www.postman.com/meta/whatsapp-business-platform/documentation/wlk6lh4/whatsapp-cloud-api/

## Fields that must remain unknown unless a separate authorized source supplies them

The documented endpoints above do not provide a public arbitrary-number lookup for:

- whether any arbitrary consumer number is registered on WhatsApp;
- account creation or registration year for an arbitrary number;
- private profile data, contact lists, or linked-device inventory;
- suspicious-account flags;
- the labels `Exclusive`, `Standard`, or `Low` as a universal WhatsApp account tier;
- Agent AI classification for an arbitrary number.

Do not infer these values from a successful HTTP response, number prefix, business-profile presence, or a missing error. Represent absent values as unknown / not available.

## Import and analysis contract

Every Inspect result should retain:

- source type and source name;
- import timestamp;
- number of unique individual rows actually present;
- whether the stored history list was truncated;
- source summary statistics, when supplied;
- year distribution, when supplied;
- consistency warnings when subtotals do not reconcile.

The following checks are warnings, not automatic corrections:

- registered + not registered versus the report total;
- with bio + without bio versus registered;
- Exclusive + Standard + Low versus Business Meta;
- year-distribution total versus the registered total;
- individual rows listed versus the report summary total.

Agent AI may overlap a Business tier and must not be added to the three tier subtotals unless the source explicitly defines it as a disjoint category.


## Imported business profile fields

For authorized WABA exports, JSON/CSV rows can also include display_phone_number, phone_number_id, verified_name, and quality_rating, plus the business profile fields about, address, description, vertical, email, websites, and profile_picture_handle. Inspect retains these as source-provided fields. quality_rating is displayed as the source value (for example, Green / Yellow / Red / NA); it is not derived from number prefixes.

The Business profile field about is kept separate from a consumer account bio. A Business profile signal can establish that an imported row is a Business record, but it does not create a registration year, suspicious flag, Agent AI label, or custom tier.

## Inspect quality and coverage metrics

For each import, Inspect records the number of raw rows, parsed rows, unique normalized numbers, merged duplicates, and invalid rows. Duplicate rows are merged by normalized number; the source summary is preserved separately and is never silently replaced with counts from a partial record list.

Per-record coverage is shown independently for registration, bio, Business status, Business tier, Agent AI, registration year, suspicious flag, new-account status, and imported Business profile fields. A coverage percentage means only that the field was present on that share of listed individual rows; it is not a success rate for the entire report.


Duplicate normalized numbers are merged into one individual record. When two duplicate rows contain incompatible known values (for example, different registration statuses or Business tiers), Inspect retains the first known value and records the conflicting field names. These conflicts are included in diagnostics, the import audit, per-record detail, history, and the exported report; they are not silently reconciled.

The record breakdown separates yes / no / unknown values. Unknown is not treated as no. Agent AI remains independent from the Business tier totals and may overlap with Business classifications.

## Backend implementation requirements for an official provider

1. Complete Meta app setup and obtain the required review/permissions for the intended product.
2. Use an OAuth / Embedded Signup flow for a business owner or authorized administrator.
3. Exchange and store access tokens server-side in a secret store.
4. Validate the user's permission to the WABA and Phone Number IDs on every server-side request.
5. Fetch only the WABA and phone numbers granted to that business.
6. Normalize API responses into a source-tagged schema; never fill unavailable fields with guessed values.
7. Keep audit logs, revocation, retention limits, and deletion controls for imported business data.
