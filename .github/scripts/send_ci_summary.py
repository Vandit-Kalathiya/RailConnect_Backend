#!/usr/bin/env python3
"""Aggregate RailConnect CI pipeline results, publish step summary, and send email."""

from datetime import datetime, timezone
from email.message import EmailMessage
import html
import os
from pathlib import Path
import smtplib
import ssl

SMTP_HOST = "smtp.gmail.com"
SMTP_PORT = 465

SERVICES = [
    ("api-gateway", "API_GATEWAY"),
    ("user-service", "USER_SERVICE"),
    ("train-catalog-service", "TRAIN_CATALOG"),
    ("booking-service", "BOOKING_SERVICE"),
    ("payment-service", "PAYMENT_SERVICE"),
    ("notification-service", "NOTIFICATION_SERVICE"),
    ("feedback-service", "FEEDBACK_SERVICE"),
    ("insight-service", "INSIGHT_SERVICE"),
    ("simulation-service", "SIMULATION_SERVICE"),
]


def status_pill(result: str) -> str:
    colors = {
        "success": ("#166534", "#dcfce7"),
        "failure": ("#991b1b", "#fee2e2"),
        "cancelled": ("#92400e", "#fef3c7"),
        "skipped": ("#4b5563", "#f3f4f6"),
    }
    fg, bg = colors.get(result, ("#374151", "#e5e7eb"))
    return (
        f'<span style="display:inline-block;padding:2px 8px;border-radius:12px;'
        f'font-size:12px;font-weight:600;color:{fg};background:{bg};">'
        f"{html.escape(result.upper())}</span>"
    )


def collect_report() -> dict:
    detect_result = os.environ.get("DETECT_CHANGES_RESULT", "unknown") or "unknown"
    rows = []
    for name, prefix in SERVICES:
        rows.append({
            "name": name,
            "changed": os.environ.get(f"{prefix}_CHANGED", "false") or "false",
            "result": os.environ.get(f"{prefix}_RESULT", "skipped") or "skipped",
            "tests": os.environ.get(f"{prefix}_TESTS", "") or "-",
            "tags": os.environ.get(f"{prefix}_TAGS", "") or "-",
        })

    all_results = [detect_result] + [r["result"] for r in rows]
    if "failure" in all_results:
        overall, badge_color, badge_bg, emoji = "FAILED", "#dc2626", "#fef2f2", "❌"
    elif "cancelled" in all_results:
        overall, badge_color, badge_bg, emoji = "CANCELLED", "#d97706", "#fffbeb", "⚠️"
    elif all(r["result"] == "skipped" for r in rows):
        overall, badge_color, badge_bg, emoji = "SKIPPED (No Service Changes)", "#4b5563", "#f3f4f6", "⏭️"
    else:
        overall, badge_color, badge_bg, emoji = "SUCCEEDED", "#16a34a", "#f0fdf4", "✅"

    repo = os.environ.get("GITHUB_REPOSITORY", "")
    ref_name = os.environ.get("GITHUB_REF_NAME", "")
    event_name = os.environ.get("GITHUB_EVENT_NAME", "")
    sha = os.environ.get("GITHUB_SHA", "")
    short_sha = sha[:7] if sha else "N/A"
    actor = os.environ.get("GITHUB_ACTOR", "")
    run_id = os.environ.get("GITHUB_RUN_ID", "")
    run_number = os.environ.get("GITHUB_RUN_NUMBER", "")
    run_attempt = os.environ.get("GITHUB_RUN_ATTEMPT", "1")
    server_url = os.environ.get("GITHUB_SERVER_URL", "https://github.com")
    run_url = f"{server_url}/{repo}/actions/runs/{run_id}"
    commit_url = f"{server_url}/{repo}/commit/{sha}" if sha else run_url
    commit_msg = (os.environ.get("COMMIT_MESSAGE", "N/A") or "N/A").splitlines()[0]

    return {
        "detect_result": detect_result,
        "rows": rows,
        "overall": overall,
        "badge_color": badge_color,
        "badge_bg": badge_bg,
        "emoji": emoji,
        "repo": repo,
        "ref_name": ref_name,
        "event_name": event_name,
        "short_sha": short_sha,
        "actor": actor,
        "run_number": run_number,
        "run_attempt": run_attempt,
        "run_url": run_url,
        "commit_url": commit_url,
        "commit_msg": commit_msg,
        "pr_num": os.environ.get("PR_NUMBER", ""),
        "pr_url": os.environ.get("PR_URL", ""),
        "push_image": os.environ.get("PUSH_IMAGE", "false"),
        "timestamp": datetime.now(timezone.utc).strftime("%Y-%m-%d %H:%M:%S UTC"),
        "passed_count": sum(1 for r in rows if r["result"] == "success"),
        "failed_count": sum(1 for r in rows if r["result"] == "failure"),
        "cancelled_count": sum(1 for r in rows if r["result"] == "cancelled"),
        "skipped_count": sum(1 for r in rows if r["result"] == "skipped"),
        "total_tests": sum(int(r["tests"]) for r in rows if r["tests"].isdigit()),
    }


def render_html(report: dict) -> str:
    template_path = Path(__file__).with_name("ci_summary_template.html")
    template = template_path.read_text(encoding="utf-8")

    service_rows_html = "".join(
        "<tr>"
        f"<td style='padding:8px 12px;border-bottom:1px solid #e5e7eb;font-family:monospace;'>{html.escape(r['name'])}</td>"
        f"<td style='padding:8px 12px;border-bottom:1px solid #e5e7eb;'>{html.escape(r['changed'])}</td>"
        f"<td style='padding:8px 12px;border-bottom:1px solid #e5e7eb;'>{status_pill(r['result'])}</td>"
        f"<td style='padding:8px 12px;border-bottom:1px solid #e5e7eb;text-align:right;'>{html.escape(r['tests'])}</td>"
        f"<td style='padding:8px 12px;border-bottom:1px solid #e5e7eb;font-family:monospace;font-size:12px;'>{html.escape(r['tags'])}</td>"
        "</tr>"
        for r in report["rows"]
    )

    pr_row = ""
    if report["pr_num"] and report["pr_url"]:
        pr_row = (
            "<tr><td style='padding:6px 12px;color:#6b7280;'>Pull Request</td>"
            f"<td style='padding:6px 12px;'><a href='{html.escape(report['pr_url'])}'>#{html.escape(report['pr_num'])}</a></td></tr>"
        )

    replacements = {
        "{{BADGE_BG}}": report["badge_bg"],
        "{{BADGE_COLOR}}": report["badge_color"],
        "{{EMOJI}}": report["emoji"],
        "{{OVERALL_STATUS}}": html.escape(report["overall"]),
        "{{PASSED_COUNT}}": str(report["passed_count"]),
        "{{FAILED_COUNT}}": str(report["failed_count"]),
        "{{CANCELLED_COUNT}}": str(report["cancelled_count"]),
        "{{SKIPPED_COUNT}}": str(report["skipped_count"]),
        "{{TOTAL_TESTS}}": str(report["total_tests"]),
        "{{REPOSITORY}}": html.escape(report["repo"]),
        "{{EVENT_NAME}}": html.escape(report["event_name"]),
        "{{REF_NAME}}": html.escape(report["ref_name"]),
        "{{PR_ROW}}": pr_row,
        "{{COMMIT_URL}}": html.escape(report["commit_url"]),
        "{{SHORT_SHA}}": html.escape(report["short_sha"]),
        "{{COMMIT_MSG}}": html.escape(report["commit_msg"]),
        "{{ACTOR}}": html.escape(report["actor"]),
        "{{RUN_URL}}": html.escape(report["run_url"]),
        "{{RUN_NUMBER}}": html.escape(report["run_number"]),
        "{{RUN_ATTEMPT}}": html.escape(report["run_attempt"]),
        "{{DETECT_STATUS_PILL}}": status_pill(report["detect_result"]),
        "{{PUSH_IMAGE}}": html.escape(report["push_image"]),
        "{{TIMESTAMP}}": html.escape(report["timestamp"]),
        "{{SERVICE_ROWS}}": service_rows_html,
    }
    for token, value in replacements.items():
        template = template.replace(token, value)
    return template


def render_plain_text(report: dict) -> str:
    lines = [
        f"RailConnect CI Pipeline: {report['overall']}",
        f"Repository: {report['repo']}",
        f"Branch/Ref: {report['ref_name']} ({report['event_name']})",
        f"Commit: {report['short_sha']} - {report['commit_msg']}",
        f"Triggered By: {report['actor']}",
        f"Total Tests Executed: {report['total_tests']}",
        f"Run URL: {report['run_url']}",
        "",
        "Services:",
    ]
    for r in report["rows"]:
        lines.append(f"- {r['name']}: {r['result']} (changed={r['changed']}, tests={r['tests']}, tags={r['tags']})")
    return "\n".join(lines)


def write_step_summary(report: dict) -> None:
    summary_path = os.environ.get("GITHUB_STEP_SUMMARY")
    if not summary_path:
        return
    with open(summary_path, "a", encoding="utf-8") as f:
        f.write(f"## {report['emoji']} CI Pipeline Summary: {report['overall']}\n\n")
        f.write(f"- **Branch / Ref:** `{report['ref_name']}` ({report['event_name']})\n")
        f.write(f"- **Commit:** `{report['short_sha']}` — {report['commit_msg']}\n")
        f.write(f"- **Triggered By:** {report['actor']}\n")
        f.write(f"- **Total Tests Executed:** {report['total_tests']}\n\n")
        f.write("| Service | Changed | Status | Tests | Docker Tags |\n")
        f.write("| :--- | :--- | :--- | ---: | :--- |\n")
        for r in report["rows"]:
            f.write(f"| `{r['name']}` | `{r['changed']}` | `{r['result']}` | {r['tests']} | `{r['tags']}` |\n")


def send_email(subject: str, plain_body: str, html_body: str) -> None:
    username = os.environ.get("MAIL_USERNAME", "").strip()
    password = os.environ.get("MAIL_PASSWORD", "").strip()
    if not username or not password:
        print("::warning::Skipping CI summary email because MAIL_USERNAME or MAIL_PASSWORD secret is not configured.")
        return

    msg = EmailMessage()
    msg["Subject"] = subject
    msg["From"] = f"RailConnect CI <{username}>"
    msg["To"] = username
    msg.set_content(plain_body)
    msg.add_alternative(html_body, subtype="html")

    context = ssl.create_default_context()
    with smtplib.SMTP_SSL(SMTP_HOST, SMTP_PORT, context=context) as server:
        server.login(username, password)
        server.send_message(msg)
    print(f"CI summary email sent to {username}.")


def main() -> None:
    report = collect_report()
    write_step_summary(report)
    subject = f"{report['emoji']} [RailConnect CI] {report['overall']} — {report['ref_name']} ({report['short_sha']}) #{report['run_number']}"
    html_body = render_html(report)
    plain_body = render_plain_text(report)
    send_email(subject, plain_body, html_body)


if __name__ == "__main__":
    main()
