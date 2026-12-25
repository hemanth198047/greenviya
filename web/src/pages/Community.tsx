import { GroupChallenges, Picture } from './Shared';
import { Attachment, Exchanges } from './Social';
import { useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { api } from '../api';
import { Empty, Field, Form, Options, State, date, label, text, useLoad } from '../ui';
import { Workspace } from './Workspace';
import { t as tr } from '../i18n';

export interface Group { id: string; name: string; description: string | null; groupType: string; locality: string | null; visibility: string; memberCount: number; role: 'OWNER' | 'MODERATOR' | 'MEMBER' | null }
interface Post { id: string; groupId: string; groupName: string; authorId: string; authorName: string; kind: string; body: string; createdAt: string; likes: number; liked: boolean; commentCount: number; following: boolean }
interface Comment { id: string; authorId: string; authorName: string; body: string }
const TYPES = ['APARTMENT', 'NEIGHBOURHOOD', 'SCHOOL', 'COLLEGE', 'COMPANY', 'NGO', 'VILLAGE', 'CITY', 'CLUB', 'ENVIRONMENTAL'];

async function report(targetType: string, targetId: string) {
  const reason = prompt('Why are you reporting this?');
  if (!reason?.trim()) return;
  await api('/reports', 'POST', { targetType, targetId, reason });
  alert('Thank you. The report has been recorded.');
}

function Comments({ postId, canReply }: { postId: string; canReply: boolean }) {
  const { data, error, reload } = useLoad(() => api<Comment[]>(`/posts/${postId}/comments`), [postId]);
  return (
    <div className="comments">
      <State data={data} error={error}>{() => <>{data!.map((c) => (
        <p key={c.id}><strong>{c.authorName}</strong> {c.body} <button className="link" onClick={() => report('COMMENT', c.id)}>{tr('Report')}</button></p>
      ))}</>}</State>
      {canReply && <Form submit={tr('Reply')} onSubmit={async (v) => { await api(`/posts/${postId}/comments`, 'POST', v); reload(); }}>
        <Field label={tr('Your reply')}><input name="body" required maxLength={2000} /></Field>
      </Form>}
    </div>
  );
}

function PostList({ posts, canAct, canModerate, reload }: { posts: Post[]; canAct: boolean; canModerate: boolean; reload: () => void }) {
  const me = useLoad(() => api<{ id: string }>('/me/id'), []).data?.id;
  const [open, setOpen] = useState('');
  const act = (path: string, method: string) => api(path, method).then(reload).catch((e: Error) => alert(e.message));
  if (!posts.length) return <Empty title={tr('No posts yet')} />;
  return (
    <>{posts.map((p) => (
      <article key={p.id} className="card post">
        <small><strong><Link to={`/people/${p.authorId}`}>{p.authorName}</Link></strong> · <Link to={`/community/${p.groupId}`}>{p.groupName}</Link> · {label(p.kind)} · {date(p.createdAt)}</small>
        <p className="pre">{p.body}</p>
        <Attachment path={`/posts/${p.id}/photo`} canAdd={p.authorId === me} />
        {p.kind === 'EXCHANGE' && canAct && <Exchanges postId={p.id} />}
        <div className="actions">
          {canAct && <button className="ghost" aria-pressed={p.liked} onClick={() => act(`/posts/${p.id}/like`, p.liked ? 'DELETE' : 'PUT')}>{p.liked ? '♥' : '♡'}{' '}{tr('Helpful')}{' '}{p.likes || ''}</button>}
          <button className="ghost" onClick={() => setOpen(open === p.id ? '' : p.id)}>{tr('Replies')}{' '}{p.commentCount || ''}</button>
          <button className="link" onClick={() => act(`/users/${p.authorId}/follow`, p.following ? 'DELETE' : 'PUT')}>{p.following ? 'Unfollow' : 'Follow'}</button>
          <button className="link" onClick={() => report('POST', p.id)}>{tr('Report')}</button>
          <button className="link" onClick={() => { if (confirm(`Block ${p.authorName}? You will no longer see each other's posts.`)) act(`/users/${p.authorId}/block`, 'PUT'); }}>{tr('Block')}</button>
          {p.authorId === me && <button className="link" onClick={() => { const body = prompt(tr('Edit post'), p.body); if (body?.trim()) api(`/posts/${p.id}`, 'PUT', { body }).then(reload).catch((e: Error) => alert(e.message)); }}>{tr('Edit')}</button>}
          {canModerate && <button className="link" onClick={() => { if (confirm('Delete this post?')) act(`/posts/${p.id}`, 'DELETE'); }}>{tr('Delete')}</button>}
        </div>
        {open === p.id && <Comments postId={p.id} canReply={canAct} />}
      </article>
    ))}</>
  );
}

export function CommunityPage() {
  const [q, setQ] = useState('');
  const [following, setFollowing] = useState(false);
  const groups = useLoad(() => api<Group[]>(`/groups?q=${encodeURIComponent(q)}`), [q]);
  const feed = useLoad(() => api<Post[]>(`/feed?followingOnly=${following}`), [following]);
  const blocked = useLoad(() => api<{ userId: string; displayName: string }[]>('/blocks'));
  const nav = useNavigate();
  return (
    <>
      <h1>{tr('Green community')}</h1>
      <p className="muted">{tr('Other members see your display name. Do not post home addresses or children\'s details.')}</p>
      <input type="search" aria-label={tr('Search groups')} placeholder={tr('Search groups by name or place')} value={q} onChange={(e) => setQ(e.target.value)} />
      <State data={groups.data} error={groups.error}>{() => groups.data!.length ? <div className="cards">{groups.data!.map((g) => (
        <Link key={g.id} to={`/community/${g.id}`} className="card"><h3>{g.name}</h3><p>{label(g.groupType)}{g.locality ? ` · ${g.locality}` : ''}</p><small>{g.memberCount}{' '}{tr('member(s) ·')}{' '}{g.role ? label(g.role) : 'Public'}</small></Link>
      ))}</div> : <Empty title={tr('No groups found')}><p>{tr('Start one for your apartment, school or neighbourhood.')}</p></Empty>}</State>
      <details><summary>{tr('Start a group')}</summary>
        <Form submit="Create group" onSubmit={async (v) => { const g = await api<Group>('/groups', 'POST', { name: v.name, groupType: v.groupType, visibility: v.visibility, locality: text(v.locality), description: text(v.description) }); nav(`/community/${g.id}`); }}>
          <Field label={tr('Name')}><input name="name" required maxLength={100} /></Field>
          <div className="grid2">
            <Field label={tr('Type')}><select name="groupType"><Options values={TYPES} /></select></Field>
            <Field label={tr('Who can see it')}><select name="visibility" defaultValue="PRIVATE"><option value="PRIVATE">{tr('Private: join with a code')}</option><option value="PUBLIC">{tr('Public: anyone can join')}</option></select></Field>
            <Field label={tr('Locality')}><input name="locality" /></Field>
          </div>
          <Field label={tr('Description')}><textarea name="description" /></Field>
        </Form>
      </details>
      <details><summary>{tr('Join with a code')}</summary>
        <Form submit={tr('Join group')} onSubmit={async (v) => { const r = await api<{ groupId: string }>('/groups/join-by-code', 'POST', v); nav(`/community/${r.groupId}`); }}>
          <Field label={tr('Code')}><input name="code" required /></Field>
        </Form>
      </details>
      <section><h2>{tr('Your feed')}</h2>
        <label className="check"><input type="checkbox" checked={following} onChange={(e) => setFollowing(e.target.checked)} />{' '}{tr('Only people I follow')}</label>
        <State data={feed.data} error={feed.error}>{() => <PostList posts={feed.data!} canAct canModerate={false} reload={() => { feed.reload(); blocked.reload(); }} />}</State>
      </section>
      {!!blocked.data?.length && <details><summary>{tr('Blocked people')}</summary><ul className="list">{blocked.data.map((b) => (
        <li key={b.userId}>{b.displayName}<button className="ghost" onClick={async () => { await api(`/users/${b.userId}/block`, 'DELETE'); blocked.reload(); feed.reload(); }}>{tr('Unblock')}</button></li>
      ))}</ul></details>}
    </>
  );
}

interface Member { userId: string; displayName: string; role: string }
interface Reported { id: string; targetType: string; content: string; reason: string }

function People({ group }: { group: Group }) {
  const members = useLoad(() => api<Member[]>(`/groups/${group.id}/members`), [group.id]);
  const moderator = group.role === 'OWNER' || group.role === 'MODERATOR';
  const queue = useLoad(() => moderator ? api<Reported[]>(`/groups/${group.id}/reports`) : Promise.resolve([] as Reported[]), [group.id]);
  const [code, setCode] = useState('');
  const run = (p: Promise<unknown>) => p.then(() => { members.reload(); queue.reload(); }).catch((e: Error) => alert(e.message));
  return (
    <>
      {moderator && <section><h2>{tr('Moderation')}</h2>
        <button className="ghost" onClick={async () => setCode((await api<{ code: string }>(`/groups/${group.id}/join-code`, 'POST')).code)}>{tr('New join code')}</button>
        {code && <p className="banner">{tr('Join code (replaces any earlier one):')}{' '}<code>{code}</code></p>}
        <ul className="list">{queue.data?.map((r) => <li key={r.id}><div><strong>{r.content}</strong><small>{tr('Reported:')}{' '}{r.reason}</small></div>
          <div className="actions"><button onClick={() => run(api(`/groups/${group.id}/reports/${r.id}/resolve`, 'POST', { hide: true }))}>{tr('Hide')}</button>
            <button className="ghost" onClick={() => run(api(`/groups/${group.id}/reports/${r.id}/resolve`, 'POST', { hide: false }))}>{tr('Keep')}</button></div></li>)}</ul>
        {queue.data?.length === 0 && <p className="muted">{tr('No open reports.')}</p>}
      </section>}
      <section><h2>{tr('Members')}</h2>
        <State data={members.data} error={members.error}>{() => <ul className="list">{members.data!.map((m) => (
          <li key={m.userId}><div><strong>{m.displayName}</strong><small>{label(m.role)}</small></div>
            <div className="actions">
              {group.role === 'OWNER' && m.role !== 'OWNER' && <button className="ghost" onClick={() => run(api(`/groups/${group.id}/members/${m.userId}`, 'PUT', { role: m.role === 'MEMBER' ? 'MODERATOR' : 'MEMBER' }))}>{m.role === 'MEMBER' ? 'Make moderator' : 'Make member'}</button>}
              {moderator && m.role === 'MEMBER' && <button className="ghost" onClick={() => { if (confirm(`Remove and ban ${m.displayName}?`)) run(api(`/groups/${group.id}/members/${m.userId}?ban=true`, 'DELETE')); }}>{tr('Ban')}</button>}
            </div></li>
        ))}</ul>}</State>
      </section>
    </>
  );
}

export function GroupPage() {
  const { id } = useParams();
  const nav = useNavigate();
  const group = useLoad(() => api<Group>(`/groups/${id}`), [id]);
  const posts = useLoad(() => api<Post[]>(`/groups/${id}/posts`), [id]);
  const [tab, setTab] = useState('Posts');
  const g = group.data;
  const moderator = g?.role === 'OWNER' || g?.role === 'MODERATOR';
  return (
    <State data={g} error={group.error}>{() => (
      <>
        <h1>{g!.name}</h1>
        <p className="muted">{label(g!.groupType)} · {label(g!.visibility)} · {g!.memberCount}{' '}{tr('member(s)')}</p>
        {g!.description && <p>{g!.description}</p>}
        <Picture kind="group" id={g!.id} canEdit={moderator} />
        {!g!.role && <button onClick={async () => { await api(`/groups/${id}/join`, 'POST'); group.reload(); }}>{tr('Join group')}</button>}
        {g!.role && <div className="actions">{['Posts', 'Workspace', 'People'].map((t) => <button key={t} className={tab === t ? '' : 'ghost'} aria-pressed={tab === t} onClick={() => setTab(t)}>{t}</button>)}</div>}
        {tab === 'Posts' && <>
          {g!.role && <Form submit="Post" onSubmit={async (v) => { await api(`/groups/${id}/posts`, 'POST', v); posts.reload(); }}>
            <Field label={tr('Type')}><select name="kind"><Options values={moderator ? ['UPDATE', 'QUESTION', 'EXCHANGE', 'ANNOUNCEMENT'] : ['UPDATE', 'QUESTION', 'EXCHANGE']} /></select></Field>
            <Field label={tr('Message')}><textarea name="body" required maxLength={4000} /></Field>
          </Form>}
          <State data={posts.data} error={posts.error}>{() => <PostList posts={posts.data!} canAct={!!g!.role} canModerate={moderator} reload={posts.reload} />}</State>
        </>}
        {tab === 'Workspace' && g!.role && <Workspace groupId={g!.id} canDecide={moderator} />}
        {tab === 'People' && g!.role && <People group={g!} />}
        {tab === 'Posts' && g!.role && <GroupChallenges groupId={g!.id} moderator={moderator} />}
        {g!.role === 'OWNER' && tab === 'People' && <button className="danger" onClick={async () => { if (confirm('Delete this group and everything in it? This cannot be undone.')) { await api(`/groups/${id}`, 'DELETE'); nav('/community'); } }}>{tr('Delete group')}</button>}
        {g!.role && g!.role !== 'OWNER' && <button className="link" onClick={async () => {
          if (!confirm('Leave this group?')) return;
          const self = await api<{ id: string }>('/me/id');
          await api(`/groups/${id}/members/${self.id}`, 'DELETE');
          nav('/community');
        }}>{tr('Leave group')}</button>}
      </>
    )}</State>
  );
}
