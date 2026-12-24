// Draft wording for the owner to have reviewed by a lawyer before launch. It describes what the software does.
const DRAFT = 'Draft. Not yet reviewed by a lawyer. The operator of this site must complete and approve it before launch.';

export function PrivacyPage() {
  return (
    <main className="auth legal" id="content">
      <h1>Privacy policy</h1>
      <p>If this server uses them: photos of your space are sent to the AI service only when you ask for them to be read; search by meaning sends your question to an embeddings service; an in-app purchase is checked with Apple or Google. Two-step sign-in keeps an encrypted key.</p>
      <p className="advice">{DRAFT}</p>
      <h2>What is stored</h2>
      <p>Your email address, display name and password hash; the household details you choose to give; your gardens, plants, care records, photos, journal and observations; posts, orders and volunteering records if you use those features.</p>
      <p>Location is stored only when you choose to add it. Photo metadata, including GPS position, is removed from uploads.</p>
      <h2>Who else receives data</h2>
      <p>Only the services the operator has switched on: an AI service (only if you allow it in Settings), a weather service (an approximate location), a payment provider, an email server, Google (if you sign in with Google) and a push notification service.</p>
      <h2>Children</h2>
      <p>Accounts are for people aged 18 or older. Children use a limited mode on an adult's account.</p>
      <h2>Your choices</h2>
      <p>Download a copy of your data or delete your account in Settings. See <a href="/delete-account">how to delete your account</a>.</p>
      <h2>Contact</h2>
      <p>Signed-in users can write to us from Help. The operator must add a contact address and retention periods here.</p>
      <p><a href="/">Back to Greenviya</a></p>
    </main>
  );
}

export function TermsPage() {
  return (
    <main className="auth legal" id="content">
      <h1>Terms of use</h1>
      <p className="advice">{DRAFT}</p>
      <p>You must be 18 or older. Post only what you have the right to share, and never the location of rare wildlife or another person's private details.</p>
      <p>Plant, health and safety information and AI answers can be wrong. Do not eat, or give a person or animal, any plant on the strength of this app alone.</p>
      <p>Sellers and project organisers are responsible for their own listings, services and claims. Greenviya does not verify organisations or certify impact.</p>
      <p><a href="/">Back to Greenviya</a></p>
    </main>
  );
}

export function DeleteAccountPage() {
  return (
    <main className="auth legal" id="content">
      <h1>Delete your account</h1>
      <p>In the web app, sign in and open Settings, then choose Delete my account. In the mobile app, open More, then Delete my account.</p>
      <p>This removes your account, the gardens you own and their contents. Open orders and refunds must be finished first. Backups expire on the operator's schedule.</p>
      <p>Signed up with Google and have no password? Use “Forgot your password?” to set one first.</p>
      <p><a href="/">Sign in</a></p>
    </main>
  );
}
