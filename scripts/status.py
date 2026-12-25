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
f("auth", "Authentication", "Register, sign in, rotating refresh tokens, sign out, rate limit", issues=["Password reset, email verification and Google sign-in need provider setup"])
f("onboarding", "Onboarding and starting plan", "Space, sunlight, budget and goals; rule-based plan")
f("profile", "Profile and personas", "Preferences, units, time zone, optional coarse location")
f("gardens", "My Garden", "Create, view and delete gardens")
f("gardens", "Garden sharing", "Owner, editor, viewer; one-time invitation codes")
f("species", "Plant catalogue", "Searchable starter catalogue with toxicity notes", issues=["28 species, not expert reviewed"])
f("plants", "Digital plant passport", "Plant profile, history and IDs")
f("plants", "Growth records", "Care events and height/spread measurements")
f("care", "Adaptive care engine", "Intervals adjust for pot, light, weather and soil feedback")
f("care", "Tasks and calendar", "Due care, personal tasks, week to year calendar")
f("weather", "Weather awareness", "Forecast, alerts, rain advice, cache", status="Requires external configuration", integ="Requires external configuration", deps=["Open-Meteo (commercial use needs a paid plan)"])
f("journal", "Nature journal", "Private searchable entries with tags", phase=2)
f("notifications", "In-app notifications", "Care and weather notices, preferences, quiet hours", issues=["Email needs a provider"])
f("dashboard", "Home dashboard", "Today's care, counts, weather, starting plan")
f("web", "Design system and PWA shell", "Light and dark themes, responsive navigation", be="Not required", db="Not required")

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
f("impact", "Impact dashboard", "Personal user-reported totals, printable", phase=4, issues=["Community view not built"])
f("account", "Data export and account deletion", "JSON export; permanent deletion", issues=["ZIP export includes photos"])
f("plants", "Plant QR labels", "QR code opening the authorised profile", db="Not required", be="Not required")
f("mobile", "Android application foundation", "Expo app: sign in, today's care", db="Not required", issues=["Never run on a device"])

# ---- Batch 3
def b3(module, feature, desc, issues=(), **kw):
    f(module, feature, desc, phase=3, issues=issues, **kw)

b3("community", "Green Community", "Public and private groups, roles and join codes", ["No group photos or challenges"])
b3("community", "Posts and replies", "Updates, questions, announcements, exchange posts, helpful marks", ["One photo per post"])
b3("community", "Following and feed", "Follow members and filter the feed", ["No public profiles or expert verification"])
b3("community", "Moderation and safety", "Report, block, ban, auto-hide, anti-spam limits", ["Age is self-declared (18+), not verified"])
b3("community", "Apartment gardening", "Proposals, votes and recorded approvals", ["No proposal photos or plans"])
b3("community", "Collaborative garden management", "Task board and gardening days with RSVP", ["No group announcements by notification"])
b3("community", "Shared expenses", "Record who paid what", ["No split or settlement calculation"])
b3("community", "Tool and seed shelf", "Offer, borrow and return", [])
b3("explore", "Nature discovery", "Places with search, filters, distance, favourites and visits", ["User submitted, unverified", "No place photos"])
b3("explore", "Interactive maps", "Map of places and observations", ["Needs a tile provider (VITE_MAP_TILE_URL)"], status="Requires external configuration", integ="Requires external configuration", deps=["Map tile provider"], be="Not required", db="Not required")
b3("biodiversity", "Biodiversity observations", "Private or shared records with photo and protected locations", ["Short sensitive-species list", "No citizen science export or AI identification"])
b3("biodiversity", "Community identification", "Suggestions and agreement counts", ["No expert verification"])
b3("biodiversity", "Checklist and seasonal trends", "Personal checklist and monthly counts", [])
b3("academy", "Nature Academy", "Courses, lessons, quizzes, progress and certificates", ["Three short unreviewed courses", "No video or authoring tool"])
b3("kids", "Green Kids", "Games and activities, nickname profiles, records, children's mode", ["Children's mode is a convenience, not a security boundary", "No teacher controls; four activities", "Parental-consent law not assessed"])

# ---- Batch 4
def b4(module, feature, desc, issues=(), **kw):
    f(module, feature, desc, phase=4, issues=issues, **kw)

b4("auth", "Age confirmation", "18+ self-declaration at sign-up; required for features that connect people", ["Self-declared, not verified; no parental-consent path"])
b4("restore", "Environmental projects", "Projects with goals, visibility, status, staff and updates", ["Editing details beyond status is not built"])
b4("restore", "GIS capabilities", "Site boundaries, approximate area, map pins", ["No PostGIS, polygon drawing or layers", "Self-intersecting boundaries are not rejected"])
b4("restore", "Forest Builder", "Tree counts per species from area and spacing, sapling cost", ["No suitability, layering or maintenance advice", "Only four tree species in the catalogue"])
b4("restore", "Tree lifecycle management", "Tagged trees, repeated checks, survival, due list, CSV", ["No tree photos or offline field entry", "Lists show at most 1000 trees"])
b4("restore", "Tree QR labels", "Printable labels that open the tree for participants", ["100 labels at a time; scanning not tried on a phone"], db="Not required", be="Not required")
b4("notification", "Volunteer activity reminders", "In-app reminder two days before an activity, with an off switch", ["In-app only; no push or email"])
b4("restore", "Volunteer management", "Activities with capacity and waitlist, attendance, hours, participation record", ["No skills matching"])
b4("restore", "Impact verification", "Reported figures with evidence photo and second-person review", ["Not third-party certification; the project lead chooses the checker"])
b4("org", "Organization dashboards", "Members, roles, join codes and totals across projects", ["Organizations are not verified", "CSV report only"])
b4("org", "School modules", "Classes, teams, activities and completion with no pupil accounts", ["No curriculum content or parent view"])

# ---- Batch 5
def b5(module, feature, desc, issues=(), **kw):
    f(module, feature, desc, phase=5, issues=issues, **kw)

b5("market", "Nursery portal", "Business registration, approval, listings and stock", ["No business editing, photos or staff accounts"])
b5("market", "Marketplace", "Search, orders, stock reservation, pickup or delivery", ["No product photos, cart, delivery charges, taxes or invoices", "One item per order in the web app"])
b5("market", "Ratings and reviews", "One review per completed order", [])
b5("market", "Professional services", "Service listings and booking requests with preferred date", ["No availability calendar or quotes"])
b5("payments", "Payments", "Hosted Razorpay payment links with signed webhook", ["Never run against Razorpay", "No seller payouts: collecting for other sellers needs split settlement and legal review", "Refunds are made outside the app"], status="Requires external configuration", integ="Requires external configuration", deps=["Razorpay account and keys"])
b5("payments", "Refund tracking", "Refund-due list recorded by an administrator", ["Moves no money"])
b5("csr", "Corporate CSR and NGO", "Programmes, project invitations with consent, totals and CSV report", ["Allocations are records only", "No statutory CSR filing format"])
b5("admin", "Admin portal", "Business approvals and site-wide moderation", ["Administrators are set by configuration", "No multi-factor sign-in for administrators"])
b5("admin", "Account suspension", "Suspend and restore accounts, ending sessions", [])
b5("admin", "Audit log viewer", "Latest 200 entries", [])
b5("admin", "Product analytics", "Aggregate counts and weekly new accounts, no tracking scripts", ["No funnels or retention"])

# ---- Batch 6
def b6(module, feature, desc, phase, issues=(), **kw):
    f(module, feature, desc, phase=phase, issues=issues, **kw)

ext = dict(status="Requires external configuration", integ="Requires external configuration")
b6("offline", "Offline sync", "Web: saved due list and queued care completions, replayed once", 1, ["Care completions only; nothing else works offline", "A replayed completion is dated when it is sent", "Never exercised in a browser"], be="Not required", db="Not required")
b6("push", "Push notifications", "Phone registration and delivery through Expo's push service", 1, ["Needs an EAS project ID and PUSH_PROVIDER=expo", "Never sent to the live service; delivery receipts are not checked"], deps=["Expo project and push credentials"], **ext)
b6("design", "Garden designer", "To-scale 2D plan, saved designs, sun and toxicity warnings", 2, ["No drag to move; remove and place again", "No spacing or companion-planting rules"])
b6("encyclopedia", "Nature encyclopedia", "Browse by category, detail pages, related plants", 2, ["Plants only; 28 unreviewed species"], be="Implemented")
b6("plan", "Subscription foundation", "Free and Plus plans, higher AI quota, assigned by an administrator", 2, ["No billing or purchase flow"])
b6("iot", "Smart Garden IoT", "Device keys, sensor readings, dry-soil notice", 6, ["No hardware tested", "Readings are never pruned", "No device control"])
b6("agent", "Advanced AI agents", "Goal to dated plan; tasks added only on confirmation", 6, ["Single planning agent", "Not verified against a real provider"], deps=["AI provider"], **ext)
b6("voice", "Voice companion", "Dictate questions and read answers aloud with browser speech support", 6, ["Depends on browser support; audio may go to the browser maker", "No hands-free conversation"], be="Not required", db="Not required")
b6("3d", "3D visualization", "Rotatable projection of a saved plan", 6, ["Indicative shapes only; no terrain, shade or AR"], be="Not required", db="Not required")
b6("insights", "Predictive intelligence", "Soil dry-out estimate and observed care intervals", 6, ["Simple statistics, not a trained model", "Accuracy never measured"])
b6("i18n", "Localization", "Hindi and Kannada navigation and sign-in", 6, ["Partial: all other text is English", "Not reviewed by native speakers", "Web only"], status="In progress", be="Not required", db="Not required", remaining="Translate remaining screens, review, localise server messages")
b6("ios", "iOS application", "Shared Expo app with iOS configuration", 6, ["JavaScript bundle exports; native app never built or run", "Needs macOS or EAS build and an Apple developer account"], status="In progress", be="Not required", db="Not required", integ="Requires external configuration", remaining="Native build, device run, store setup")

# ---- Batch 7
def b7(module, feature, desc, phase, issues=(), **kw):
    f(module, feature, desc, phase=phase, issues=issues, **kw)

mail = dict(status="Requires external configuration", integ="Requires external configuration", deps=["SMTP server"])
b7("auth", "Password reset", "Emailed single-use link; ends all sessions", 1, ["Never sent through a real mail provider", "Web only"], **mail)
b7("auth", "Email verification", "Emailed confirmation link and resend", 1, ["Unverified accounts are not restricted", "Web only"], **mail)
b7("auth", "Google sign-in", "Server-checked Google ID token; safe account linking", 1, ["Needs GOOGLE_CLIENT_ID and email", "Never run against Google", "Web only"], status="Requires external configuration", integ="Requires external configuration", deps=["Google OAuth client"])
b7("notifications", "Email summaries", "Daily or weekly summary of unread notices", 1, ["Never sent through a real mail provider"], **mail)
b7("billing", "Plus purchase and billing history", "30 days at a time by hosted payment page", 2, ["No automatic renewal, invoices, tax or refunds for subscriptions", "Never run against Razorpay", "Billing records are deleted with the account"], status="Requires external configuration", integ="Requires external configuration", deps=["Razorpay", "PLUS_PRICE_MINOR"])
b7("engage", "Badges", "Progress badges from own records", 2)
b7("engage", "Challenges", "Opt-in dated challenges with progress", 2, ["Individual only; no teams"])
b7("learn", "Flashcards", "Plant flashcards from the catalogue", 3, ["Web only"], be="Not required", db="Not required")
b7("kids", "Interactive story", "A short branching nature story", 3, ["One story"], be="Not required", db="Not required")
b7("support", "Support requests", "Member requests and administrator replies", 5, ["No attachments or email replies"])
b7("admin", "Feature flags", "Switch eight areas off for everyone", 5, ["Menu updates on reload"])
b7("admin", "Catalogue and article management", "Edit plants, publish sourced articles, add challenges", 5, ["Articles are plain text; none are written yet"])

# ---- Batch 8
def b8(module, feature, desc, phase, issues=(), **kw):
    f(module, feature, desc, phase=phase, issues=issues, **kw)

b8("market", "Shopping basket", "Basket in the browser, ordered per seller", 5, ["Kept in one browser only"], db="Not required", be="Not required")
b8("market", "Delivery management", "Flat delivery charge, stages and tracking reference", 5, ["No courier integration or distance pricing"])
b8("market", "Returns", "Request within seven days, seller decision, refund marked due", 5, ["Refunds are made outside the app", "No photos or disputes"])
b8("services", "Quotations", "Request, price, accept into a booking", 5, ["No attachments or negotiation thread", "Accepted quotes are paid like other orders"])
b8("market", "Seller analytics", "Orders, completed, paid value and top items for 90 days", 5)
b8("design", "Drag-and-drop layout", "Move plants on the plan by dragging", 2, ["Plants and pots only; no paths, beds or structures"], be="Not required", db="Not required")
b8("design", "Layout suggestions", "Rule-based arrangement and crowding warnings", 2, ["Rough spacing rules, not expert reviewed", "Not AI; no photo or floor-plan upload"], be="Not required", db="Not required")
b8("design", "Shopping list and upkeep", "Quantities, pot sizes, soil, tools, schedule and own prices", 2, ["Not linked to marketplace listings"], be="Not required", db="Not required")
b8("iot", "Sensor simulator", "Made-up readings for devices marked as simulated", 6)
b8("iot", "Sensor history charts", "Seven days of soil, temperature and light", 6)

# ---- Batch 9 (mobile)
def b9(feature, desc, issues=()):
    f("mobile", feature, desc, phase=1, issues=["Never run on a device or emulator", *issues], be="Implemented", db="Implemented")

b9("Mobile sign-up and password reset request", "Create an account or ask for a reset link")
b9("Mobile gardens and plants", "Create gardens, add plants, view passports", ["Cannot edit or delete"])
b9("Mobile care recording", "Record care events and history")
b9("Mobile camera", "Plant photos and observation photos", ["No photo gallery view or AI identification"])
b9("Mobile tasks", "View, add and complete tasks")
b9("Mobile journal", "Write and read entries")
b9("Mobile observations", "Record nature observations", ["No location or maps"])
b9("Mobile encyclopedia", "Browse and search plants, saved for offline")
b9("Mobile alerts", "In-app notices")
b9("Mobile tree inspections", "Record survival checks for project teams")
b9("Mobile offline sync", "Saved lists, send queue, replay-safe records and clear status", ["Edits are not offered offline, so there is no conflict merging", "Photos wait in app storage until sent"])

# ---- Batch 10 (languages, quality, launch readiness)
def b10(feature, desc, issues=()):
    f("quality", feature, desc, phase=1, issues=list(issues), be="Implemented", db="Implemented")

b10("Web Hindi and Kannada", "Interface text on all web screens", ["Machine drafted; needs native review", "Some sentences are translated in fragments", "Server messages and content stay in English"])
b10("Mobile Hindi and Kannada", "Interface text and language choice", ["Machine drafted; needs native review"])
b10("Account deletion on mobile", "Delete the account inside the app", ["Never run on a device"])
b10("Privacy, terms and deletion pages", "Public pages reachable signed out", ["Draft wording; needs legal review"])
b10("Sign-in hardening", "Per-account lockout, weak password refusal, sensor rate limit", ["Per-address limits are kept per server"])
b10("Web security headers", "Content security policy and related headers in nginx", ["Not checked against a deployed site"])
b10("API documentation off by default", "Served only when API_DOCS=true")
b10("Web accessibility basics", "Skip link, page titles and focus after navigation", ["No screen reader or contrast audit"])
b10("Store preparation", "Icons, splash, build profiles, listing and data safety drafts", ["Nothing submitted; needs developer accounts"])
b10("Automated test starter", "Unit and HTTP rule tests run in CI", ["Covers only a small part of the features"])
b10("Dependency update checks", "Weekly Dependabot configuration")

# ---- Batch 11 (restoration)
def b11(feature, desc, issues=()):
    f("restoration", feature, desc, phase=4, issues=list(issues), fe="Implemented", be="Implemented", db="Implemented")

b11("Site assessment", "Ecosystem, land history, vegetation, threats, rainfall and permission")
b11("Planting safeguards", "No planting without assessment and permission; expert approval for grassland, wetland, forest and large sites", ["Relies on honest assessment; no map-based check"])
b11("Expert review", "Administrator-named experts approve or reject; project members cannot review their own", ["Qualifications are checked by the administrator, not the system"])
b11("Native species suggestions", "Catalogue trees native to a named region", ["Catalogue is small and unreviewed; broad regions only"])
b11("Tree care log", "Watering, mulching, protection and other care")
b11("Caretakers", "Name a participant for each tree")
b11("Tree replacement", "Replacement linked to the dead tree")
b11("Survival reports", "30, 90, 180, 365 days and yearly, with CSV")
b11("Tree stages", "Pledged, purchased, planted, verified, surviving, lost, replaced")
b11("Milestones", "Dates and dependencies")
b11("Risk register", "Likelihood, impact and mitigation")
b11("Project templates", "Tree planting, community garden, cleanup")
b11("Volunteer profile", "Skills, availability and area")
b11("Activity jobs", "Task assignment and equipment")

# ---- Batch 12 (weather, gardens, food, units)
def b12(feature, desc, issues=()):
    f("garden", feature, desc, phase=2, issues=list(issues), fe="Implemented", be="Implemented", db="Implemented")

b12("Weather warnings", "Heat, frost, wind, heavy rain and dry spell, per garden", ["Needs a weather service configured; fixed thresholds"])
b12("Soil and growth stage in schedules", "Both change the next care interval")
b12("Calendar views", "Week, month, season and year, grouped by month")
b12("Planting windows", "Sowing months narrowed by forecast temperatures", ["Peninsular India months only"])
b12("Recommendation filters", "Fragrance, privacy, shade, native region, water estimate and sowing months", ["Catalogue flags unreviewed"])
b12("More garden types", "Rooftop, microgreens, pollinator, native, bonsai, terrarium")
b12("Garden photos and sunlight zones", "Several photos, named light zones")
b12("Equipment list", "Items per garden")
b12("Garden health score", "Explained sum of overdue care, open health problems and losses")
b12("Photo health reading", "AI reading of a plant photo", ["Needs an AI service; never verified live"])
b12("Health follow-up", "Record the outcome of a problem")
b12("Expert consultation", "Questions answered by named experts", ["No experts until the administrator adds them"])
b12("Food growing", "Microgreens, seed saving, crop rotation, family plan, savings", ["Family quantities are rough and unreviewed"])
b12("Imperial units", "Web converts temperature, rain, area, volume and weight", ["Mobile and site maps stay metric"])

# ---- Batch 13 (knowledge, identification, companion, journal)
def b13(feature, desc, issues=()):
    f("knowledge", feature, desc, phase=5, issues=list(issues), fe="Implemented", be="Implemented", db="Implemented")

b13("Further plant facts", "Lifespan, propagation, flowering, soil, invasive status", ["Empty until experts fill them in"])
b13("Expert corrections", "Named experts correct and review entries, with a revision record")
b13("Topics beyond plants", "Birds, insects, fungi, ecosystems, with references and reading levels", ["No entries until experts write them"])
b13("Multi-photo identification", "Up to four photos of one plant", ["Needs an AI service; never verified live"])
b13("Wildlife AI suggestions", "Suggestions for your own observation photo", ["Needs an AI service"])
b13("Expert verification", "Experts verify others' observations")
b13("Distance search and place photos", "Radius filter and photos of places")
b13("Citizen science export", "Darwin Core CSV and links", ["No direct upload to other databases"])
b13("GBIF name check", "Optional taxonomy lookup", ["Off by default; never verified live"])
b13("Companion with sources", "Looks up the library and care list, cites entries, accepts a photo", ["Keyword search, no vectors; never verified live"])
b13("Journal summaries and timeline", "Monthly and yearly, optional AI write-up")
b13("Weekly briefing", "Care, overdue and tasks for the week")

# ---- Batch 14 (community, designer, market, plans, notifications, admin)
def b14(feature, desc, issues=()):
    f("platform", feature, desc, phase=6, issues=list(issues), fe="Implemented", be="Implemented", db="Implemented")

b14("Designer elements and tracing", "Paths, lawn, seating, water, irrigation; trace over a floor plan photo")
b14("AI layout", "Proposed layout from wishes", ["Needs an AI service; never verified live"])
b14("Companion planting", "Expert-written pairs and design warnings", ["Empty until experts write pairs"])
b14("Shared garden goals", "Goals and progress for a household")
b14("Direct messages", "Between group members, with block and report")
b14("Post and proposal photos", "One photo each")
b14("Seed exchange", "Request, accept, hand over")
b14("Seller qualification and location", "Administrator-checked mark and nearby search", ["Checked by hand by the administrator"])
b14("Seller figures and commission", "Orders, revenue, top items, commission", ["Commission is recorded, not collected"])
b14("Appointments", "Offer, book and cancel times")
b14("Restricted species", "Administrator list blocks listings", ["Text match only"])
b14("More plans", "Family, professional, community, enterprise", ["No billing for these; no app store billing"])
b14("Notification categories", "Project, learning, order and appointment notices")
b14("Operations screens", "System, AI tokens, subscriptions, adoption, announcements")
b14("Analytics consent", "Adoption figures count only those who agreed")

# ---- Batch 15 (learning, kids, onboarding, home, themes, sensors)
def b15(feature, desc, issues=()):
    f("platform", feature, desc, phase=6, issues=list(issues), fe="Implemented", be="Implemented", db="Implemented")

b15("Course authoring", "Experts write courses, lessons and quizzes and publish them", ["Needs listed experts"])
b15("Lesson videos", "A link to a video on another site", ["Videos are not hosted by Greenviya"])
b15("Assignments", "Learner work and author feedback")
b15("Learning paths", "Ordered courses with progress", ["Empty until experts make paths"])
b15("Kids controls", "Grown-up chooses games per child")
b15("Kids guide", "Animated sprout character")
b15("Onboarding detail", "Climate, existing plants, photos of the space", ["Not yet used by recommendations"])
b15("Home sections", "Group posts, projects, courses, links by persona", ["Nearby is a place-name match"])
b15("Themes", "System, light, dark and high contrast")
b15("Plant drawings", "A line drawing per plant category", ["Not species photographs"])
b15("Sensor alert rules", "Notify above or below a value")
b15("Manual watering requests", "A device may fetch a time-limited request", ["No hardware has been tried"])
b15("Device health", "Silent-device warning and daily reading count")

# ---- Batch 16 (platform, operations, integrations)
def b16(feature, desc, issues=()):
    f("platform", feature, desc, phase=7, issues=list(issues), fe="Implemented", be="Implemented", db="Implemented")

b16("Encrypted file storage", "AES-256-GCM when a key is set", ["Database encryption depends on the host"])
b16("S3 storage", "Amazon S3 or compatible", ["Never tried against a real service"])
b16("Virus scanning", "ClamAV daemon before storing", ["Tested against a stand-in only; needs a ClamAV server"])
b16("Request log and counters", "Request id, one line per request, error counts")
b16("Backups", "Backup and restore-check scripts", ["Scheduling and off-site copies are up to the operator"])
b16("HTTPS deployment files", "Caddy proxy and health monitor script", ["Never deployed"])
b16("AI fallback, cache and cost", "Second provider, one-day cache, cost estimate", ["Never verified live"])
b16("AI evaluation set", "Four wording checks against a running server", ["Needs an AI service; small"])
b16("AI settings", "Daily use and history deletion")
b16("Staff roles", "Support, moderation and content roles")
b16("Offline plant edits", "Phone edits with conflict detection", ["Never run on a device"])
b16("Plant identification service", "Pl@ntNet as an alternative", ["Needs a key; never verified live"])
b16("Citizen science", "Links, and iNaturalist and eBird sightings", ["Off until configured; never verified live"])
b16("Timeline", "Journal, care and plants in one list")

f("platform", 'Two-step sign-in', 'Authenticator codes, one-time recovery codes, optional requirement for administrators', phase=17, fe="Implemented", be="Implemented", db="Implemented")
f("platform", 'Specialist assistants', "Ten narrow assistants with fixed read-only access to the person's own records", phase=17, fe="Implemented", be="Implemented", db="Implemented")
f("platform", 'Model by task', 'AI_MODEL_<TASK> chooses another model of the same service', phase=17, fe="Implemented", be="Implemented", db="Implemented")
f("platform", 'Paid plan checkout', 'Every paid plan can be priced and bought', phase=17, fe="Implemented", be="Implemented", db="Implemented")
f("platform", 'Billing history', 'Payments listed with their plan', phase=17, fe="Implemented", be="Implemented", db="Implemented")
f("platform", 'Commission statements', 'Monthly totals for sellers and administrators; settlement recorded', phase=17, fe="Implemented", be="Implemented", db="Implemented")
f("platform", 'Retention figures', 'Week 2 and week 5 activity for consented accounts', phase=17, fe="Implemented", be="Implemented", db="Implemented")
f("platform", 'Climate in recommendations', 'Climate from onboarding affects plant suggestions', phase=17, fe="Implemented", be="Implemented", db="Implemented")
f("platform", 'Existing plants in recommendations', 'Plants already owned are marked and ranked lower', phase=17, fe="Implemented", be="Implemented", db="Implemented")
f("platform", 'Mobile two-step sign-in', 'Code entry on the mobile sign-in screen', phase=17, fe="Implemented", be="Implemented", db="Implemented")
f("mobile", 'Mobile: around you', "Screen in the Expo app; typechecked, not run on a device", phase=18, fe="Implemented", be="Implemented", db="Implemented")
f("mobile", 'Mobile: plant suggestions', "Screen in the Expo app; typechecked, not run on a device", phase=18, fe="Implemented", be="Implemented", db="Implemented")
f("mobile", 'Mobile: specialist assistants', "Screen in the Expo app; typechecked, not run on a device", phase=18, fe="Implemented", be="Implemented", db="Implemented")
f("mobile", 'Mobile: messages', "Screen in the Expo app; typechecked, not run on a device", phase=18, fe="Implemented", be="Implemented", db="Implemented")
f("mobile", 'Mobile: courses and quizzes', "Screen in the Expo app; typechecked, not run on a device", phase=18, fe="Implemented", be="Implemented", db="Implemented")
f("mobile", 'Mobile: volunteering record', "Screen in the Expo app; typechecked, not run on a device", phase=18, fe="Implemented", be="Implemented", db="Implemented")
f("mobile", 'Mobile: garden goals', "Screen in the Expo app; typechecked, not run on a device", phase=18, fe="Implemented", be="Implemented", db="Implemented")
f("mobile", 'Mobile: sensor readings', "Screen in the Expo app; typechecked, not run on a device", phase=18, fe="Implemented", be="Implemented", db="Implemented")
f("mobile", 'Mobile: two-step sign-in settings', "Screen in the Expo app; typechecked, not run on a device", phase=18, fe="Implemented", be="Implemented", db="Implemented")
f("mobile", 'Mobile: add proposed tasks and see plan', "Screen in the Expo app; typechecked, not run on a device", phase=18, fe="Implemented", be="Implemented", db="Implemented")
f('platform', 'PostGIS when available', 'Spatial index for nearby sellers; plain SQL otherwise', status='Implemented', phase=19, fe="Implemented", be="Implemented", db="Implemented")
f('platform', 'pgvector search by meaning', 'Library search by embeddings when configured', status='Requires external configuration', phase=19, fe="Implemented", be="Implemented", db="Implemented")
f('platform', 'Library indexing', 'Administrators rebuild the meaning index', status='Requires external configuration', phase=19, fe="Implemented", be="Implemented", db="Implemented")
f('platform', 'Seller currencies', 'A business lists in one of 11 currencies, fixed after first listing', status='Implemented', phase=19, fe="Implemented", be="Implemented", db="Implemented")
f('platform', 'Currency-safe totals', 'Orders, quotes, commission and sales keep currencies apart; online payment INR only', status='Implemented', phase=19, fe="Implemented", be="Implemented", db="Implemented")
f('platform', 'Google Play purchase check', 'Server verifies subscriptions before applying a plan', status='Requires external configuration', phase=19, fe="Implemented", be="Implemented", db="Implemented")
f('platform', 'App Store purchase check', 'Server verifies transactions before applying a plan', status='Requires external configuration', phase=19, fe="Implemented", be="Implemented", db="Implemented")
f('platform', 'Store purchase reuse protection', 'A purchase applies to one account', status='Implemented', phase=19, fe="Implemented", be="Implemented", db="Implemented")
f('platform', 'Home layout by persona', 'Families, organisations and professionals see their sections first', status='Implemented', phase=19, fe="Implemented", be="Implemented", db="Implemented")
f('platform', 'Search index screen', 'Administrator control for the meaning index', status='Implemented', phase=19, fe="Implemented", be="Implemented", db="Implemented")
f('web', 'Space photo reading', 'AI describes a photo of the space', status='Requires external configuration', phase=20, fe="Implemented", be="Implemented", db="Implemented")
f('web', 'Use light level from photo', 'The person accepts the suggested light for recommendations', status='Implemented', phase=20, fe="Implemented", be="Implemented", db="Implemented")
f('mobile', 'Offline lesson completion', 'Queued and safe to repeat', status='Implemented', phase=20, fe="Implemented", be="Implemented", db="Implemented")
f('mobile', 'Offline goal progress', 'Queued as an absolute number', status='Implemented', phase=20, fe="Implemented", be="Implemented", db="Implemented")
f('platform', 'Two-step code guess limit', 'Wrong codes limited when turning it on or off', status='Implemented', phase=20, fe="Implemented", be="Implemented", db="Implemented")
f('platform', 'Logo and social card', 'SVG artwork', status='Implemented', phase=20, fe="Implemented", be="Implemented", db="Implemented")
f('web', 'Public landing page', '/welcome.html', status='Implemented', phase=20, fe="Implemented", be="Implemented", db="Implemented")
f('platform', 'Store listing draft', 'docs/marketing/STORE_LISTING.md, needs owner approval', status='Implemented', phase=20, fe="Implemented", be="Implemented", db="Implemented")
f('platform', 'Security self-review', 'docs/SECURITY_REVIEW.md, not independent', status='Implemented', phase=20, fe="Implemented", be="Implemented", db="Implemented")
f('platform', 'Hindi and Kannada for newest screens', 'Machine drafted', status='Implemented', phase=20, fe="Implemented", be="Implemented", db="Implemented")
f('platform', 'Tamil and Telugu core screens', 'Machine drafted; navigation, sign-in and daily screens only', status='In progress', phase=20, fe="Implemented", be="Implemented", db="Implemented")
f("auth", "Sign-out ends access at once", "Access tokens stop working when their session is signed out", phase=21, fe="Implemented", be="Implemented", db="Implemented")
f("auth", "Shared sign-in throttle", "Failed sign-ins counted in the database across servers", phase=21, fe="Implemented", be="Implemented", db="Implemented")
f("auth", "Optional verified-email rule", "REQUIRE_VERIFIED_EMAIL blocks public writing until verified", phase=21, fe="Implemented", be="Implemented", db="Implemented")
f("account", "Suspension appeals", "Appeal, review and answer", phase=21, fe="Implemented", be="Implemented", db="Implemented")
f("account", "ZIP export and safer deletion", "Photos included; shared gardens pass to another member", phase=21, fe="Implemented", be="Implemented", db="Implemented")
f("admin", "Audit search and CSV", "Search and download the audit log", phase=21, fe="Implemented", be="Implemented", db="Implemented")
f("restoration", "Edit projects and check boundaries", "Project editing; self-crossing boundaries refused", phase=21, fe="Implemented", be="Implemented", db="Implemented")
f("community", "Edit posts and comments", "Authors can correct their own text", phase=21, fe="Implemented", be="Implemented", db="Implemented")
f("community", "Expense shares", "Equal split balances for a group", phase=21, fe="Implemented", be="Implemented", db="Implemented")
f("market", "Edit businesses and reply to reviews", "Business editing and seller replies", phase=21, fe="Implemented", be="Implemented", db="Implemented")
f("market", "Commission payment", "Sellers pay a month of commission by payment link", phase=21, fe="Implemented", be="Implemented", db="Implemented")
f("knowledge", "Edit courses and lessons", "Teacher API for corrections", phase=21, fe="Implemented", be="Implemented", db="Implemented")
f("platform", "Community impact totals", "Counts across public projects", phase=21, fe="Implemented", be="Implemented", db="Implemented")
f("platform", "Sensor history pruning", "Old readings removed after SENSOR_KEEP_DAYS", phase=21, fe="Implemented", be="Implemented", db="Implemented")

f("community", "Group photo", "One picture per group", phase=22, fe="Implemented", be="Implemented", db="Implemented")
f("market", "Listing and business photos", "One picture each, shown to buyers", phase=22, fe="Implemented", be="Implemented", db="Implemented")
f("restoration", "Tree photos", "One picture per registered tree", phase=22, fe="Implemented", be="Implemented", db="Implemented")
f("platform", "Support attachments", "One picture per support request", phase=22, fe="Implemented", be="Implemented", db="Implemented")
f("community", "Announcement notices", "Group members are told about announcements", phase=22, fe="Implemented", be="Implemented", db="Implemented")
f("restoration", "Volunteer reminder email", "Sent with the in-app reminder when mail is set up", phase=22, fe="Implemented", be="Implemented", db="Implemented")
f("restoration", "Opportunity matching", "Open activities ordered by locality and skills", phase=22, fe="Implemented", be="Implemented", db="Implemented")
f("community", "Public profiles", "Opt-in page with name, bio and contributions", phase=22, fe="Implemented", be="Implemented", db="Implemented")
f("community", "Group challenges", "Team target counted from members who join", phase=22, fe="Implemented", be="Implemented", db="Implemented")
f("org", "Organisation report", "CSV of projects, trees and hours", phase=22, fe="Implemented", be="Implemented", db="Implemented")
f("market", "Order summary", "Printable record, not a tax invoice", phase=22, fe="Implemented", be="Implemented", db="Implemented")
f("market", "Quotation messages", "Buyer and seller talk about a quote", phase=22, fe="Implemented", be="Implemented", db="Implemented")
f("knowledge", "Course editing screen", "Teachers correct courses and lessons", phase=22, fe="Implemented", be="Implemented", db="Implemented")

f("mobile", "Marketplace browse and order", "Listings, ordering, quotation request", phase=23, fe="Implemented", be="Implemented", db="Implemented", issues=["Never run on a device or emulator"])
f("mobile", "My orders", "Order list, cancel, payment link", phase=23, fe="Implemented", be="Implemented", db="Implemented", issues=["Never run on a device or emulator"])
f("mobile", "Quotations", "Accept, decline, messages", phase=23, fe="Implemented", be="Implemented", db="Implemented", issues=["Never run on a device or emulator"])
f("mobile", "Community", "Groups, posts, replies, challenges", phase=23, fe="Implemented", be="Implemented", db="Implemented", issues=["Never run on a device or emulator"])
f("mobile", "Projects and volunteering sign-up", "Project updates and activity sign-up", phase=23, fe="Implemented", be="Implemented", db="Implemented", issues=["Never run on a device or emulator"])
f("mobile", "Organisations", "Join by code and dashboard", phase=23, fe="Implemented", be="Implemented", db="Implemented", issues=["Never run on a device or emulator"])
f("mobile", "Green Kids profiles", "Child profiles and recorded activities", phase=23, fe="Implemented", be="Implemented", db="Implemented", issues=["Never run on a device or emulator"])
f("mobile", "Edit and delete gardens and plants", "Rename, change status, delete", phase=23, fe="Implemented", be="Implemented", db="Implemented", issues=["Never run on a device or emulator"])
f("mobile", "Photo gallery", "Plant photo timeline with removal", phase=23, fe="Implemented", be="Implemented", db="Implemented", issues=["Never run on a device or emulator"])
f("mobile", "Plant identification", "Photo to AI identification", phase=23, fe="Implemented", be="Implemented", db="Implemented", issues=["Never run on a device or emulator"])
f("mobile", "Profile and email verification", "Public profile and verification email", phase=23, fe="Implemented", be="Implemented", db="Implemented", issues=["Never run on a device or emulator"])

# ---- Not built yet
def todo(module, feature, phase):
    f(module, feature, feature, status="Not started", phase=phase, fe="Not started", be="Not started",
      db="Not started", remaining="Build")

DONE = {x["feature"] for x in F}
for phase, names in {
    1: ["Photo upload", "Plant identification", "AI companion", "Android application foundation", "Offline sync", "Push notifications"],
    2: ["Plant health assessment", "Plant recommendations", "Garden designer", "Kitchen gardening and harvests", "Soil and composting", "Nature encyclopedia", "Subscription foundation"],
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
