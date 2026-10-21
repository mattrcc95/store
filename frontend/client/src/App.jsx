import { useEffect, useRef, useState } from 'preact/hooks';

import { api } from '../../shared/api.js';
import { useLoad, useLoggedIn, useRoute } from '../../shared/hooks.js';
import {
	CreateUserForm, ErrorBanner, Field, Loaded, Loading, LoginPage, NotFound, Page, ProfilePage, Shell, UserPage,
	UserTable,
} from '../../shared/ui.jsx';

// Store client: for ADMIN and REGULAR users. Everybody manages their own profile; an ADMIN also manages the
// REGULAR users of their organization (list, view, create, delete). Everybody browses the article catalog.
// The SUPER_ADMIN uses the master console.

export function App() {
	return useLoggedIn()
		? <ClientApp />
		: <LoginPage appName="Store" subtitle="Log in to your organization's account."
			allowedRoles={['ADMIN', 'REGULAR']}
			wrongRoleMessage="The SUPER_ADMIN logs in to the master console, not here." />;
}

function ClientApp() {
	const route = useRoute();
	const me = useLoad(() => api('/users/me'), []);
	if (me.error) return <main class="content"><ErrorBanner error={me.error} /></main>;
	if (!me.data) return <main class="content"><Loading /></main>;

	const isAdmin = me.data.role === 'ADMIN';
	const nav = [
		...(isAdmin ? [{ href: '#/users', label: 'Users', active: route[0] === 'users' }] : []),
		{ href: '#/articles', label: 'Articles', active: route[0] === 'articles' },
		{ href: '#/profile', label: 'My profile', active: route[0] === 'profile' },
	];
	return (
		<Shell appName="Store" nav={nav} me={me.data}>
			<ClientPage route={route} me={me.data} isAdmin={isAdmin} onProfileSaved={me.reload} />
		</Shell>
	);
}

function ClientPage({ route, me, isAdmin, onProfileSaved }) {
	const [section, id] = route;
	if (!section) return isAdmin ? <UsersPage me={me} /> : <ProfilePage me={me} showId={false} onSaved={onProfileSaved} />;
	if (section === 'profile' && !id) return <ProfilePage me={me} showId={false} onSaved={onProfileSaved} />;
	if (section === 'articles' && !id) return <ArticlesPage />;
	if (isAdmin && section === 'users' && !id) return <UsersPage me={me} />;
	// Whoever an ADMIN can open, they can delete (only REGULARs of their own organization are visible).
	if (isAdmin && section === 'users') {
		return <UserPage id={id} back={{ href: '#/users', label: 'Users' }} canDelete={() => true} showId={false} />;
	}
	return <NotFound />;
}

function UsersPage({ me }) {
	const users = useLoad(() => api('/users'), []);
	return (
		<Page title={`Users of ${me.organization.name}`}>
			<p class="muted">The REGULAR users of your organization. You can add and delete them, not modify them.</p>
			<Loaded result={users}>
				{(list) => <UserTable users={list} empty="No REGULAR users yet." />}
			</Loaded>
			<CreateUserForm title="Add a REGULAR user" onCreated={users.reload} />
		</Page>
	);
}

const EUROS = new Intl.NumberFormat('en-IE', { style: 'currency', currency: 'EUR' });

// Typing pauses this long before the search runs, so a word typed quickly costs one request, not one per letter.
export const SEARCH_DELAY_MS = 250;

let searches = 0;

// The list for one search term ('' = whole catalog). Each gets its own id: answers that arrive for an older
// list (the user kept typing) are dropped, even if the term is the same again.
const newCatalog = (term) => ({
	id: ++searches, term, items: [], total: null, cursor: null, done: false, loading: false, error: null,
});

// Infinite scroll over GET /articles: the first chunk (with the total), then the next one each time the marker
// under the table scrolls into view, until the backend returns no nextCursor. The search box restarts the list
// with ?q=<term> on every request.
function ArticlesPage() {
	const [text, setText] = useState('');
	const [catalog, setCatalog] = useState(() => newCatalog(''));
	const marker = useRef(null);

	useEffect(() => {
		const term = text.trim();
		if (term === catalog.term) return undefined;
		const timer = setTimeout(() => setCatalog(newCatalog(term)), SEARCH_DELAY_MS);
		return () => clearTimeout(timer);
	}, [text]);

	// A new observer after every chunk: observing reports the marker's current state at once, so chunks keep
	// coming while the marker is still on screen (e.g. a tall window that 20 rows don't fill, or a new search).
	useEffect(() => {
		if (catalog.done || catalog.loading || catalog.error) return undefined;
		const { id, term, cursor } = catalog;
		const update = (change) => setCatalog((current) => (
			current.id === id ? { ...current, ...change(current) } : current));
		const observer = new IntersectionObserver((entries) => {
			if (!entries.some((entry) => entry.isIntersecting)) return;
			observer.disconnect();
			update(() => ({ loading: true }));
			const params = new URLSearchParams();
			if (term) params.set('q', term);
			if (cursor) params.set('after', cursor);
			const query = String(params);
			api(query ? `/articles?${query}` : '/articles').then(
				(chunk) => update((current) => ({
					items: [...current.items, ...chunk.items],
					total: chunk.total ?? current.total,
					cursor: chunk.nextCursor,
					done: chunk.nextCursor === null,
					loading: false,
				})),
				(error) => update(() => ({ error, loading: false })),
			);
		});
		observer.observe(marker.current);
		return () => observer.disconnect();
	}, [catalog]);

	const { term, total } = catalog;
	return (
		<Page title="Articles">
			<Field label="Search" type="search" name="q" placeholder="Name or code" autocomplete="off" value={text}
				onInput={(e) => setText(e.currentTarget.value)} />
			{total !== null && (
				<p class="muted">{term ? `${total} found for "${term}".` : `${total} articles in the catalog.`}</p>
			)}
			{catalog.items.length > 0 && (
				<table>
					<thead><tr><th>Code</th><th>Description</th><th class="num">Price</th></tr></thead>
					<tbody>
						{catalog.items.map((article) => (
							<tr key={article.id}>
								<td>{article.code}</td>
								<td>{article.description}</td>
								<td class="num">{EUROS.format(article.price)}</td>
							</tr>
						))}
					</tbody>
				</table>
			)}
			{catalog.error && <ErrorBanner error={catalog.error} />}
			{catalog.loading && <Loading />}
			<div ref={marker} />
		</Page>
	);
}
