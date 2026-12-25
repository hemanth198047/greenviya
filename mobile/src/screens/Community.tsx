import { useState } from 'react';
import { Alert } from 'react-native';
import { api } from '../api';
import { t } from '../i18n';
import { useCached } from '../offline';
import { Button, Card, Chips, Input, Screen, nice, today, useAction } from '../ui';

type Back = { back: () => void };
interface Group { id: string; name: string; description: string | null; memberCount: number; role: string | null }
interface Post { id: string; authorName: string; kind: string; body: string; createdAt: string; commentCount: number }
interface Challenge { id: string; title: string; target: number; total: number; members: number; joined: boolean; mine: number }

export function Groups({ back }: Back) {
  const list = useCached<Group[]>('/groups');
  const [open, setOpen] = useState<Group>();
  const [code, setCode] = useState('');
  const { message, busy, run } = useAction();
  if (open) return <GroupView group={open} back={() => { setOpen(undefined); void list.reload(); }} />;
  return (
    <Screen title={t('Community')} back={back} note={message || list.note} loading={list.loading} onRefresh={list.reload}>
      {list.data?.map((g) => <Card key={g.id} title={g.name} lines={[g.description, `${t('Members')}: ${g.memberCount}`, g.role && nice(g.role)]} onPress={() => setOpen(g)}>
        {!g.role && <Button quiet title={t('Join')} disabled={busy} onPress={() => run(async () => { await api(`/groups/${g.id}/join`, 'POST'); await list.reload(); })} />}
      </Card>)}
      <Input label={t('Join code')} autoCapitalize="none" value={code} onChangeText={setCode} />
      <Button title={t('Join with code')} disabled={busy || !code.trim()} onPress={() => run(async () => {
        await api('/groups/join-by-code', 'POST', { code: code.trim() });
        setCode('');
        await list.reload();
      })} />
    </Screen>
  );
}

function GroupView({ group, back }: Back & { group: Group }) {
  const posts = useCached<Post[]>(`/groups/${group.id}/posts`);
  const [open, setOpen] = useState<Post>();
  const [kind, setKind] = useState('UPDATE');
  const [body, setBody] = useState('');
  const { message, busy, run } = useAction();
  if (open) return <Replies post={open} back={() => setOpen(undefined)} />;
  return (
    <Screen title={group.name} back={back} note={message || posts.note} loading={posts.loading} onRefresh={posts.reload}>
      {group.role && <>
        <Chips values={['UPDATE', 'QUESTION', 'EXCHANGE']} value={kind} onChange={setKind} />
        <Input label={t('Message')} value={body} onChangeText={setBody} multiline maxLength={4000} />
        <Button title={t('Post')} disabled={busy || !body.trim()} onPress={() => run(async () => {
          await api(`/groups/${group.id}/posts`, 'POST', { kind, body: body.trim() });
          setBody('');
          await posts.reload();
        })} />
        <Challenges groupId={group.id} />
      </>}
      {posts.data?.map((p) => <Card key={p.id} title={`${p.authorName} · ${nice(p.kind)}`} lines={[p.body, p.createdAt.slice(0, 10), `${t('Replies')}: ${p.commentCount}`]} onPress={() => setOpen(p)}>
        <Button quiet title={t('Report')} onPress={() => Alert.alert(t('Report'), p.body, [{ text: t('Cancel') },
          { text: t('Report'), onPress: () => { void run(async () => { await api('/reports', 'POST', { targetType: 'POST', targetId: p.id, reason: 'Reported from the mobile app' }); return t('Reported.'); }); } }])} />
      </Card>)}
    </Screen>
  );
}

function Challenges({ groupId }: { groupId: string }) {
  const base = `/groups/${groupId}/challenges`;
  const list = useCached<Challenge[]>(base);
  const { message, busy, run } = useAction();
  return (
    <>
      {!!message && <Card title={message} />}
      {list.data?.map((c) => <Card key={c.id} title={c.title} lines={[`${c.total}/${c.target}`, `${t('Members')}: ${c.members}`, c.joined && `${t('Yours')}: ${c.mine}`]}>
        <Button quiet title={c.joined ? t('Leave') : t('Join')} disabled={busy} onPress={() => run(async () => {
          await api(`${base}/${c.id}/membership`, c.joined ? 'DELETE' : 'PUT');
          await list.reload();
        })} />
      </Card>)}
    </>
  );
}

function Replies({ post, back }: Back & { post: Post }) {
  const list = useCached<{ id: string; authorName: string; body: string }[]>(`/posts/${post.id}/comments`);
  const [body, setBody] = useState('');
  const { message, busy, run } = useAction();
  return (
    <Screen title={t('Replies')} back={back} note={message || list.note} loading={list.loading} onRefresh={list.reload}>
      <Card title={post.authorName} lines={[post.body]} />
      {list.data?.map((r) => <Card key={r.id} title={r.authorName} lines={[r.body]} />)}
      <Input label={t('Reply')} value={body} onChangeText={setBody} multiline maxLength={2000} />
      <Button title={t('Send')} disabled={busy || !body.trim()} onPress={() => run(async () => {
        await api(`/posts/${post.id}/comments`, 'POST', { body: body.trim() });
        setBody('');
        await list.reload();
      })} />
    </Screen>
  );
}

interface Project { id: string; name: string; goal: string; status: string; locality: string | null }
interface Activity { id: string; title: string; startsAt: string; meetingPoint: string | null; safetyNotes: string | null; capacity: number; registered: number; myStatus: string | null }

export function Projects({ back }: Back) {
  const list = useCached<Project[]>('/projects');
  const [open, setOpen] = useState<Project>();
  if (open) return <ProjectView project={open} back={() => setOpen(undefined)} />;
  return (
    <Screen title={t('Projects')} back={back} note={list.note} loading={list.loading} onRefresh={list.reload}>
      {list.data?.map((p) => <Card key={p.id} title={p.name} lines={[p.goal, p.locality, nice(p.status)]} onPress={() => setOpen(p)} />)}
    </Screen>
  );
}

function ProjectView({ project, back }: Back & { project: Project }) {
  const activities = useCached<Activity[]>(`/projects/${project.id}/activities`);
  const updates = useCached<{ id: string; author: string | null; body: string; createdAt: string }[]>(`/projects/${project.id}/updates`);
  const { message, busy, run } = useAction();
  return (
    <Screen title={project.name} back={back} note={message || activities.note} loading={activities.loading} onRefresh={activities.reload}>
      <Card title={project.goal} lines={[project.locality, nice(project.status)]} />
      {activities.data?.filter((a) => a.startsAt.slice(0, 10) >= today()).map((a) => <Card key={a.id} title={a.title}
        lines={[new Date(a.startsAt).toLocaleString(), a.meetingPoint, a.safetyNotes, `${a.registered}/${a.capacity}`, a.myStatus && nice(a.myStatus)]}>
        <Button quiet title={a.myStatus ? t('Withdraw') : t('Sign up')} disabled={busy} onPress={() => run(async () => {
          await api(`/activities/${a.id}/signup`, a.myStatus ? 'DELETE' : 'PUT');
          await activities.reload();
        })} />
      </Card>)}
      {updates.data?.map((u) => <Card key={u.id} title={u.author ?? ''} lines={[u.body, u.createdAt.slice(0, 10)]} />)}
    </Screen>
  );
}

export function Organisations({ back }: Back) {
  const list = useCached<{ id: string; name: string; orgType: string; role: string }[]>('/organizations');
  const [open, setOpen] = useState<{ id: string; name: string }>();
  const [code, setCode] = useState('');
  const { message, busy, run } = useAction();
  if (open) return <OrgView org={open} back={() => setOpen(undefined)} />;
  return (
    <Screen title={t('Organisations')} back={back} note={message || list.note} loading={list.loading} onRefresh={list.reload}>
      {list.data?.map((o) => <Card key={o.id} title={o.name} lines={[nice(o.orgType), nice(o.role)]} onPress={() => setOpen(o)} />)}
      <Input label={t('Join code')} autoCapitalize="none" value={code} onChangeText={setCode} />
      <Button title={t('Join with code')} disabled={busy || !code.trim()} onPress={() => run(async () => {
        await api('/organizations/join-by-code', 'POST', { code: code.trim() });
        setCode('');
        await list.reload();
      })} />
    </Screen>
  );
}

function OrgView({ org, back }: Back & { org: { id: string; name: string } }) {
  const d = useCached<{ members: number; projects: number; trees: number; treesChecked: number; treesAlive: number; volunteerHours: number }>(`/organizations/${org.id}/dashboard`);
  const v = d.data;
  return (
    <Screen title={org.name} back={back} note={d.note} loading={d.loading} onRefresh={d.reload}>
      {v && <Card title={org.name} lines={[`${t('Members')}: ${v.members}`, `${t('Projects')}: ${v.projects}`, `${t('Trees registered')}: ${v.trees}`,
        `${t('Alive of checked')}: ${v.treesAlive}/${v.treesChecked}`, `${t('Volunteer hours')}: ${v.volunteerHours}`]} />}
    </Screen>
  );
}
