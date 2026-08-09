from pathlib import Path

from reportlab.lib import colors
from reportlab.lib.enums import TA_CENTER
from reportlab.lib.pagesizes import A4
from reportlab.lib.styles import ParagraphStyle, getSampleStyleSheet
from reportlab.lib.units import mm
from reportlab.platypus import (
    BaseDocTemplate,
    Frame,
    KeepTogether,
    PageBreak,
    PageTemplate,
    Paragraph,
    Spacer,
    Table,
    TableStyle,
)


ROOT = Path(__file__).resolve().parents[1]
OUTPUT = ROOT / "output" / "pdf" / "Data-Monitor-Setup-Guide.pdf"

PAGE_W, PAGE_H = A4
NAVY = colors.HexColor("#07101f")
CARD = colors.HexColor("#101b2d")
PURPLE = colors.HexColor("#9b87f5")
BLUE = colors.HexColor("#38bdf8")
GREEN = colors.HexColor("#4ade80")
MUTED = colors.HexColor("#9ca9bd")
WHITE = colors.HexColor("#f7f8fb")
ORANGE = colors.HexColor("#fb923c")


def draw_page(canvas, doc):
    canvas.saveState()
    canvas.setFillColor(NAVY)
    canvas.rect(0, 0, PAGE_W, PAGE_H, fill=1, stroke=0)
    canvas.setFillColor(PURPLE)
    canvas.setFont("Helvetica-Bold", 8)
    canvas.drawString(18 * mm, PAGE_H - 12 * mm, "DATA MONITOR  /  SETUP GUIDE")
    canvas.setFillColor(MUTED)
    canvas.setFont("Helvetica", 8)
    canvas.drawRightString(PAGE_W - 18 * mm, 10 * mm, f"Page {doc.page}")
    canvas.restoreState()


styles = getSampleStyleSheet()
title = ParagraphStyle(
    "Title", parent=styles["Title"], fontName="Helvetica-Bold", fontSize=29,
    leading=34, textColor=WHITE, spaceAfter=8 * mm,
)
subtitle = ParagraphStyle(
    "Subtitle", parent=styles["BodyText"], fontSize=12, leading=18,
    textColor=MUTED, spaceAfter=7 * mm,
)
h1 = ParagraphStyle(
    "H1", parent=styles["Heading1"], fontName="Helvetica-Bold", fontSize=20,
    leading=25, textColor=WHITE, spaceBefore=3 * mm, spaceAfter=5 * mm,
)
h2 = ParagraphStyle(
    "H2", parent=styles["Heading2"], fontName="Helvetica-Bold", fontSize=13,
    leading=17, textColor=WHITE, spaceBefore=2 * mm, spaceAfter=2 * mm,
)
body = ParagraphStyle(
    "Body", parent=styles["BodyText"], fontSize=10.2, leading=15,
    textColor=colors.HexColor("#d7deea"), spaceAfter=3 * mm,
)
small = ParagraphStyle(
    "Small", parent=body, fontSize=8.8, leading=12.5, textColor=MUTED,
)
center = ParagraphStyle("Center", parent=body, alignment=TA_CENTER)
number_style = ParagraphStyle(
    "Number", parent=body, fontName="Helvetica-Bold", fontSize=13,
    leading=16, textColor=NAVY, alignment=TA_CENTER,
)
label = ParagraphStyle(
    "Label", parent=body, fontName="Helvetica-Bold", fontSize=9,
    textColor=PURPLE, leading=11,
)


def step(number, heading, text, accent=PURPLE):
    number_box = Table([[Paragraph(str(number), number_style)]], colWidths=[10 * mm], rowHeights=[10 * mm])
    number_box.setStyle(TableStyle([
        ("BACKGROUND", (0, 0), (-1, -1), accent),
        ("VALIGN", (0, 0), (-1, -1), "MIDDLE"),
        ("BOX", (0, 0), (-1, -1), 0, accent),
    ]))
    text_cell = [Paragraph(heading, h2), Paragraph(text, body)]
    table = Table([[number_box, text_cell]], colWidths=[14 * mm, 155 * mm], hAlign="LEFT")
    table.setStyle(TableStyle([
        ("BACKGROUND", (0, 0), (-1, -1), CARD),
        ("BOX", (0, 0), (-1, -1), 0.5, colors.HexColor("#263650")),
        ("VALIGN", (0, 0), (-1, -1), "TOP"),
        ("LEFTPADDING", (0, 0), (-1, -1), 5 * mm),
        ("RIGHTPADDING", (0, 0), (-1, -1), 5 * mm),
        ("TOPPADDING", (0, 0), (-1, -1), 4 * mm),
        ("BOTTOMPADDING", (0, 0), (-1, -1), 3 * mm),
    ]))
    return KeepTogether([table, Spacer(1, 3 * mm)])


def note(heading, text, accent=BLUE):
    table = Table([[Paragraph(heading.upper(), label), Paragraph(text, body)]], colWidths=[35 * mm, 134 * mm])
    table.setStyle(TableStyle([
        ("BACKGROUND", (0, 0), (-1, -1), colors.HexColor("#0c2030")),
        ("LINEBEFORE", (0, 0), (0, -1), 3, accent),
        ("VALIGN", (0, 0), (-1, -1), "TOP"),
        ("LEFTPADDING", (0, 0), (-1, -1), 4 * mm),
        ("RIGHTPADDING", (0, 0), (-1, -1), 4 * mm),
        ("TOPPADDING", (0, 0), (-1, -1), 4 * mm),
        ("BOTTOMPADDING", (0, 0), (-1, -1), 3 * mm),
    ]))
    return KeepTogether([table, Spacer(1, 4 * mm)])


def mock_screen(title_text, rows, accent=PURPLE):
    content = [[Paragraph(title_text, h2), ""]]
    for left, right, status in rows:
        status_color = GREEN if status == "Granted" else ORANGE
        content.append([
            Paragraph(f"<b>{left}</b><br/><font color='#9ca9bd'>{right}</font>", body),
            Paragraph(status, ParagraphStyle("Status", parent=small, textColor=status_color, alignment=TA_CENTER)),
        ])
    table = Table(content, colWidths=[135 * mm, 34 * mm])
    commands = [
        ("BACKGROUND", (0, 0), (-1, -1), CARD),
        ("SPAN", (0, 0), (-1, 0)),
        ("LINEBELOW", (0, 0), (-1, 0), 1, accent),
        ("BOX", (0, 0), (-1, -1), 0.7, colors.HexColor("#263650")),
        ("INNERGRID", (0, 1), (-1, -1), 0.35, colors.HexColor("#263650")),
        ("VALIGN", (0, 0), (-1, -1), "MIDDLE"),
        ("LEFTPADDING", (0, 0), (-1, -1), 5 * mm),
        ("RIGHTPADDING", (0, 0), (-1, -1), 5 * mm),
        ("TOPPADDING", (0, 0), (-1, -1), 4 * mm),
        ("BOTTOMPADDING", (0, 0), (-1, -1), 4 * mm),
    ]
    table.setStyle(TableStyle(commands))
    return KeepTogether([table, Paragraph("Illustrative layout - Android labels vary by device.", small)])


def build():
    OUTPUT.parent.mkdir(parents=True, exist_ok=True)
    doc = BaseDocTemplate(
        str(OUTPUT), pagesize=A4, leftMargin=18 * mm, rightMargin=18 * mm,
        topMargin=20 * mm, bottomMargin=17 * mm,
        title="Data Monitor Setup and Recharge Guide",
        author="Data Monitor contributors",
        subject="First setup, packages, recharge updates, widget, and troubleshooting",
    )
    frame = Frame(doc.leftMargin, doc.bottomMargin, doc.width, doc.height, id="normal")
    doc.addPageTemplates(PageTemplate(id="guide", frames=[frame], onPage=draw_page))

    story = [
        Spacer(1, 20 * mm),
        Paragraph("Data Monitor", title),
        Paragraph("Setup and recharge guide", ParagraphStyle("CoverSub", parent=h1, textColor=PURPLE)),
        Paragraph(
            "A practical guide for granting Android access, adding SIM and WiFi packages, "
            "handling an already-running package, updating recharges, and keeping the widget reliable.",
            subtitle,
        ),
        note("Private by design", "No account, cloud, ads, or analytics. Usage profiles and package records stay in app-private local storage.", GREEN),
        note("Accuracy", "Android provides aggregate network statistics. Per-SIM and per-WiFi attribution is estimated and is not a carrier billing record.", ORANGE),
        Spacer(1, 12 * mm),
        mock_screen("What successful setup looks like", [
            ("Usage Access", "Android network statistics", "Granted"),
            ("SIM Access", "Subscriptions, slots, carriers", "Granted"),
            ("WiFi Identification", "Current network name", "Granted"),
        ]),
        PageBreak(),
        Paragraph("1. First-time Android setup", h1),
        Paragraph("Complete these steps before relying on package calculations.", subtitle),
        step(1, "Open Settings inside Data Monitor", "The Settings tab shows the current state for Usage Access, SIM Access, and WiFi Identification."),
        step(2, "Grant Usage Access", "Tap Grant access. In Android Special app access, select Data Monitor and enable usage access. Return to the app and confirm the status says Granted.", GREEN),
        step(3, "Grant SIM Access", "Allow Phone access. Data Monitor uses it to read active subscriptions, slots, and carrier names. It does not request calls, SMS, or contacts.", BLUE),
        step(4, "Grant WiFi Identification", "Allow the requested location permission. Android uses this permission gate for WiFi SSID visibility. Some phones also require system Location to be enabled."),
        step(5, "Allow background refresh", "Open Android App info, find Battery, and select Unrestricted or allow background activity if available. This is recommended for two-hour widget work; names vary by manufacturer.", ORANGE),
        step(6, "Return and refresh", "Return to Dashboard and pull down. Confirm the active connection, SIM, or WiFi name appears."),
        PageBreak(),
        Paragraph("2. Add your first package", h1),
        Paragraph("Packages are kept separately for each SIM or saved WiFi profile.", subtitle),
        step(1, "Open Packages", "Choose Packages from the bottom navigation. Find Dialog, Mobitel, or the required WiFi profile."),
        step(2, "Open the full-screen form", "Tap Add package. The full-screen form keeps dates, time, allowance, and priority easy to review. Tap empty space to hide the keyboard."),
        step(3, "Name and size the package", "Use a clear name such as Mobitel Monthly or Dialog Work. Enter allowance and optional bonus in GB."),
        step(4, "Set activation", "For a recharge activated now, tap Use current date and time. Otherwise select the start with Calendar and Clock."),
        step(5, "Set validity and priority", "Choose expiry date/time. Price is optional. Priority 0 is consumed before priority 1, then 2, and so on."),
        step(6, "Save", "Tap Save in the top-right. The package appears under that profile and the widget refresh is requested."),
        note("Multiple packages", "Packages remain separate records. Their remaining values contribute to the combined profile total, while priority controls which package consumes usage first.", GREEN),
        PageBreak(),
        Paragraph("3. Package already started before installation", h1),
        Paragraph("Use a clean baseline instead of pretending historical per-SIM data is exact.", subtitle),
        note("Important", "Data Monitor cannot reconstruct exact per-SIM usage from before it observed the connection. Android does not expose a universally reliable historical carrier counter to normal apps.", ORANGE),
        step(1, "Check the real remaining balance", "Use the carrier app, balance code, or account portal."),
        step(2, "Enter remaining allowance", "Enter what remains now, not the original full package size."),
        step(3, "Start now", "Use the current date and time so Data Monitor captures a local usage baseline."),
        step(4, "Keep the real expiry", "Enter the original package expiry date and time."),
        note("Example", "A 20 GB package began 15 days ago and currently has 8 GB left. Add an 8 GB package starting now with the original expiry date.", BLUE),
        Paragraph("Why this matters", h2),
        Paragraph("Entering the original 20 GB would make the app show data that has already been consumed. Entering the verified 8 GB aligns the application baseline with the balance at setup time.", body),
        PageBreak(),
        Paragraph("4. Add a new recharge", h1),
        Paragraph("Do not overwrite or reset the existing package.", subtitle),
        step(1, "Open the correct profile", "In Packages, choose the correct SIM or WiFi profile."),
        step(2, "Add a separate package", "Give the recharge a distinct name and enter its own allowance, bonus, validity, and price."),
        step(3, "Choose priority", "Lower numbers are consumed first. A new package can remain queued until the earlier package finishes or expires."),
        step(4, "Save and review", "Both packages remain visible. Dashboard and widget show combined remaining allowance while package cards preserve the separate balances."),
        Paragraph("Edit and delete", h2),
        Paragraph("Tap Edit below any package to change its metadata. The original activation time and usage baseline are preserved. Tap Delete and confirm to remove a record. If the consuming package is deleted, the next eligible package can be promoted.", body),
        note("No Android reset", "Data Monitor never resets Android network statistics. Application baselines define package usage.", GREEN),
        PageBreak(),
        Paragraph("5. Widget and troubleshooting", h1),
        Paragraph("The widget is informative but not a real-time service.", subtitle),
        step(1, "Add and resize", "Long-press the home screen, open Widgets, add Data Monitor, then resize vertically for the detailed layout."),
        step(2, "Refresh", "Tap Refresh for an immediate request. The widget also updates after app changes, observed connection changes, app resume, and approximately every two hours."),
        step(3, "Check battery policy", "If the widget is stale, allow unrestricted/background battery activity and open the app once."),
        mock_screen("Quick checks", [
            ("Usage unavailable", "Recheck Usage Access, return, pull down", "Check"),
            ("SIM unavailable", "Grant Phone access and enable SIM", "Check"),
            ("SSID unavailable", "Grant location; reconnect WiFi", "Check"),
            ("Widget stale", "Tap Refresh; review battery policy", "Check"),
        ], BLUE),
        Spacer(1, 5 * mm),
        note("Hotspot traffic", "Data Monitor can include tethering only when Android exposes it in accessible aggregate statistics. Coverage varies by device.", ORANGE),
        PageBreak(),
        Paragraph("6. Beta testing checklist", h1),
        Paragraph("Useful reports explain the device and the exact behavior observed.", subtitle),
        step(1, "Identify the device", "Include manufacturer, model, and Android version."),
        step(2, "Describe SIM behavior", "Report whether both SIMs appeared, which SIM was active for mobile data, and what happened after switching the active data SIM."),
        step(3, "Compare usage", "Compare Data Monitor with Android Settings or carrier information over a stated time range. Explain whether WiFi or hotspot traffic was involved."),
        step(4, "Observe the widget", "Report manual refresh, two-hour refresh, process restart, phone restart, and any stale or invisible content."),
        step(5, "Observe battery behavior", "Test for at least 24 hours and mention the selected Android battery policy."),
        note("Protect personal data", "Remove phone numbers, subscription IDs, private SSIDs, account details, screenshots containing notifications, credentials, and signing material.", ORANGE),
        note("Expected limitation", "Per-SIM and per-WiFi attribution is estimated. Report large or repeatable differences, not minor carrier/Android timing variations.", PURPLE),
    ]
    doc.build(story)
    print(OUTPUT)


if __name__ == "__main__":
    build()
