import { t } from '../i18n';

const GUIDES: [string, string[]][] = [
  ['How to start a compost bin', [
    'Choose a container with air holes and set it in shade.',
    'Start with a layer of dry leaves or cardboard.',
    'Add kitchen peels, then cover them with about twice as much dry material.',
    'Leave out meat, dairy, oil, pet waste and diseased plants.',
    'Keep it as damp as a squeezed sponge and turn it every week.',
    'It is ready when it is dark, crumbly and smells of soil.',
  ]],
  ['How to save water', [
    'Water early in the morning or in the evening.',
    'Water the soil, not the leaves.',
    'Cover bare soil with a layer of dry leaves or straw.',
    'Check the soil with a finger before watering.',
    'Collect rainwater in a covered container so that mosquitoes cannot breed.',
  ]],
];

export const Guides = () => (
  <section><h2>{t('Step-by-step guides')}</h2>
    <p className="muted">{t('General advice, not yet expert reviewed.')}</p>
    {GUIDES.map(([title, steps]) => <details key={title}><summary>{t(title)}</summary><ol>{steps.map((s) => <li key={s}>{t(s)}</li>)}</ol></details>)}
  </section>
);
