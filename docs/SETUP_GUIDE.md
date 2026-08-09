# Data Monitor setup and recharge guide

Android Settings labels vary by manufacturer and Android version. The in-app status cards are the final check: they should show **Granted**.

## First-time setup

1. Open Data Monitor and select **Settings**.
2. Under **Usage Access**, tap **Grant access**. Android opens Special app access. Select Data Monitor and enable usage access.
3. Return to Data Monitor. Under **SIM Access**, tap **Grant access** and allow Phone access. This is used for subscription IDs, slots, and carrier names; it does not read calls or SMS.
4. Under **WiFi Identification**, tap **Grant access** and allow the requested location permission. Android uses this gate for WiFi SSID visibility. System location services may also need to be on.
5. For more reliable widget updates, open **Android App info > Battery** and select **Unrestricted** or allow background activity if your device offers that setting. This is recommended, not a privileged permission.
6. Return to Data Monitor and pull down on Dashboard to refresh.

## Add the first package

1. Open **Packages**.
2. Select the correct SIM or WiFi profile.
3. Tap **Add package**.
4. Give the package a recognizable name, such as `Mobitel Monthly` or `Dialog Work`.
5. Enter allowance and optional bonus in GB.
6. For a recharge activated now, tap **Use current date and time**.
7. Select expiry date/time with the calendar and clock controls.
8. Enter optional price and priority. Priority `0` is consumed before larger numbers.
9. Tap **Save** at the top-right.

## If the package started before Data Monitor was installed

Data Monitor cannot recover exact historical per-SIM usage from before it observed the connection. Check the carrier app or balance code and enter the **remaining allowance now**, not the package's original full allowance. Use the current date/time. Tracking then begins from a clean local baseline.

Example: a 20 GB package began 15 days ago and 8 GB remains. Add an 8 GB package starting now with the original expiry date.

## Add another recharge while one is active

1. Open **Packages** and select the correct profile.
2. Tap **Add package**.
3. Enter the new package separately and give it a distinct name.
4. Choose the correct start and expiry.
5. Set its priority. The package with the lowest priority number is used first.
6. Save. Existing packages are not deleted or merged into one record; their remaining allowances are combined in the overall total.

Data Monitor never resets Android usage statistics. Each consuming package uses an application baseline. When it finishes or expires, the next eligible queued package is promoted.

## Edit or delete packages

Every profile on **Packages** shows its added packages. Tap **Edit** to change name, allowance, bonus, expiry, price, or priority. Editing preserves the original usage baseline and activation time. Tap **Delete** and confirm to remove a record. Deleting the currently consuming package allows the next eligible package to be promoted.

## Widget setup

1. Long-press an empty area of the Android home screen.
2. Choose **Widgets** and find **Data Monitor**.
3. Add the widget and resize it vertically for the detailed package layout.
4. Use **Refresh** for an immediate request. Android may still delay network-stat updates.

The widget also refreshes after app changes, observed connection changes, app resume, and approximately every two hours. Manufacturer battery controls can delay background refresh.

## Troubleshooting

- **Usage unavailable:** confirm Usage Access is granted, then return and pull down on Dashboard.
- **SIM unavailable:** grant Phone/SIM access and confirm the SIM is enabled in Android.
- **SSID unavailable:** grant WiFi identification permission, enable system location if required, and reconnect WiFi.
- **Widget stale:** tap Refresh, open the app once, and allow unrestricted/background battery activity.
- **Usage differs from carrier:** Android aggregate reporting can be delayed and per-SIM attribution is estimated. Compare over a longer interval.
- **Hotspot usage missing:** ordinary apps can show it only when Android includes it in accessible aggregate statistics.
