#!/usr/bin/env python3
"""Single source of feature status. Writes project-status.json and IMPLEMENTATION_STATUS.md."""
import json, datetime, pathlib

ROOT = pathlib.Path(__file__).resolve().parent.parent
F = []

def f(module, feature, desc, status="Implemented", phase=1, fe="Implemented", be="Implemented", db="Implemented",
      integ="Not required", deps=(), issues=(), remaining="Testing and security review"):
    F.append(dict(module=module, feature=feature, description=desc, phase=phase,
                  priority="P1" if phase <= 2 else "P2", developmentStatus=status, frontendStatus=fe,
                  backendStatus=be, databaseStatus=db, integrationStatus=integ, testStatus="Not started",
                  securityReviewStatus="Not started", dependencies=list(deps), knownIssues=list(issues),
                  remainingWork=remaining,
                  evidence="Compiles and boots; not tested" if status == "Implemented" else ""))

# ---- Batch 1
f("auth", "Authentication", "Register, sign in, rotating refresh tokens, sign out, rate limit", issues=["No email verification or password reset (needs an email provider)", "No OAuth sign-in"])
f("onboarding", "Onboarding and starting plan", "Space, sunlight, budget and goals; rule-based plan", issues=["No space photo upload in onboarding"])
f("profile", "Profile and personas", "Preferences, units, time zone, optional coarse location")
f("gardens", "My Garden", "Create, view and delete gardens", issues=["Editing a garden is available in the API only"])
f("gardens", "Garden sharing", "Owner, editor, viewer; one-time invitation codes", issues=["Removing a member is available in the API only"])
f("species", "Plant catalogue", "Searchable starter catalogue with toxicity notes", issues=["28 species, not expert reviewed"])
f("plants", "Digital plant passport", "Plant profile, history and IDs", issues=["Editing a plant is available in the API only"])
f("plants", "Growth records", "Care events and height/spread measurements")
f("care", "Adaptive care engine", "Intervals adjust for pot, light, weather and soil feedback")
f("care", "Tasks and calendar", "Due care, personal tasks, week to year calendar")
f("weather", "Weather awareness", "Forecast, alerts, rain advice, cache", status="Requires external configuration", integ="Requires external configuration", deps=["Open-Meteo (commercial use needs a paid plan)"])
f("journal", "Nature journal", "Private searchable entries with tags", phase=2)
f("notifications", "In-app notifications", "Care and weather notices, preferences, quiet hours", issues=["No push or email"])
f("dashboard", "Home dashboard", "Today's care, counts, weather, starting plan")
f("web", "Design system and PWA shell", "Light and dark themes, responsive navigation", be="Not required", db="Not required", issues=["No offline data sync"])

# ---- Batch 2
ai = dict(integ="Requires external configuration", deps=["AI provider key or self-hosted model"], issues=["Not verified against a real provider"])
f("photos", "Photo upload", "Plant photo timeline; re-encoded to strip metadata", issues=["No malware scanning", "Local disk storage only", "JPEG and PNG only"])
f("ai", "AI gateway", "Provider-independent, consent, daily quota, usage records", status="Requires external configuration", **ai)
f("ai", "Plant identification", "Photo suggestions with confidence", status="Requires external configuration", **ai)
f("ai", "AI companion", "Chat with garden context; tasks only on confirmation", status="Requires external configuration", integ="Requires external configuration", deps=["AI provider"], issues=["Not verified against a real provider", "No retrieval, citations, voice or images yet"])
f("health", "Plant health assessment", "Symptom rules, safe actions, history, follow-up task", phase=2, issues=["Rules not expert reviewed", "No photo-based assessment"])
f("recommend", "Plant recommendations", "What should I grow, with reasons", phase=2, issues=["Limited to the starter catalogue; sowing months assume peninsular India"])
f("growing", "Kitchen gardening and harvests", "Harvest weight, value and expenses", phase=2, issues=["No growing plans or crop rotation"])
f("growing", "Soil and composting", "Soil tests with pH guidance, compost batches", phase=2, issues=["No step-by-step guides"])
f("impact", "Impact dashboard", "Personal user-reported totals, printable", phase=4, issues=["Community and organization views not built"])
f("account", "Data export and account deletion", "JSON export; permanent deletion", issues=["Photo files are not in the export", "Shared gardens you own are deleted with the account"])
f("plants", "Plant QR labels", "QR code opening the authorised profile", db="Not required", be="Not required")
f("mobile", "Android application foundation", "Expo app: sign in, today's care", db="Not required", issues=["Type-checked only; never run on a device", "No camera, offline or push"])

# ---- Not built yet
def todo(module, feature, phase):
    f(module, feature, feature, status="Not started", phase=phase, fe="Not started", be="Not started",
      db="Not started", remaining="Build")

DONE = {x["feature"] for x in F}
for phase, names in {
    1: ["Photo upload", "Plant identification", "AI companion", "Android application foundation", "Offline sync", "Push notifications"],
    2: ["Plant health assessment", "Plant recommendations", "Garden designer", "Kitchen gardening and harvests", "Soil and composting", "Nature encyclopedia", "Subscription foundation"],
    3: ["Green Community", "Apartment gardening", "Nature discovery", "Biodiversity observations", "Collaborative garden management", "Nature Academy", "Green Kids"],
    4: ["Environmental projects", "Forest Builder", "Tree lifecycle management", "Volunteer management", "Impact dashboard", "GIS capabilities", "Organization dashboards", "School modules"],
    5: ["Marketplace", "Nursery portal", "Professional services", "Payments", "Corporate CSR and NGO", "Admin portal", "Product analytics"],
    6: ["Smart Garden IoT", "Advanced AI agents", "Voice companion", "3D visualization", "Predictive intelligence", "Localization", "iOS application"],
}.items():
    for n in names:
        if n not in DONE:
            todo(n.lower().replace(" ", "-"), n, phase)

now = datetime.datetime.now(datetime.timezone.utc).isoformat(timespec="seconds")
for x in F:
    x["lastUpdated"] = now
(ROOT / "project-status.json").write_text(json.dumps({"product": "Greenviya", "lastUpdated": now, "features": F}, indent=2) + "\n")

lines = ["# Implementation status", "", "Generated by `scripts/status.py`. Nothing is Tested or Verified: testing starts after coding is complete.", ""]
for phase in range(1, 7):
    lines += [f"## Phase {phase}", "", "| Feature | Status | Notes |", "|---|---|---|"]
    lines += [f"| {x['feature']} | {x['developmentStatus']} | {'; '.join(x['knownIssues'])} |" for x in F if x["phase"] == phase]
    lines.append("")
(ROOT / "IMPLEMENTATION_STATUS.md").write_text("\n".join(lines))
