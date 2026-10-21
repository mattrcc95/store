import { useEffect, useRef, useState } from 'preact/hooks';

import { api } from '../../shared/api.js';
import { useLoad, useLoggedIn, useRoute } from '../../shared/hooks.js';
import {
	CreateUserForm, ErrorBanner, Loaded, Loading, LoginPage, NotFound, Page, ProfilePage, Shell, UserPage, UserTable,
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

// Infinite scroll over GET /articles: the first chunk (with the total), then the next one each time the marker
// under the table scrolls into view, until the backend returns no nextCursor.
function ArticlesPage() {
	const [catalog, setCatalog] = useState({ items: [], total: null, cursor: null, done: false });
	const [busy, setBusy] = useState(false);
	const [error, setError] = useState(null);
	const marker = useRef(null);

	// A new observer after every chunk: observing reports the marker's current state at once, so chunks keep
	// coming while the marker is still on screen (e.g. a tall window that 20 rows don't fill).
	useEffect(() => {
		if (catalog.done || busy || error) return undefined;
		const observer = new IntersectionObserver((entries) => {
			if (!entries.some((entry) => entry.isIntersecting)) return;
			observer.disconnect();
			setBusy(true);
			api(catalog.cursor ? `/articles?after=${encodeURIComponent(catalog.cursor)}` : '/articles')
				.then((chunk) => setCatalog((previous) => ({
					items: [...previous.items, ...chunk.items],
					total: chunk.total ?? previous.total,
					cursor: chunk.nextCursor,
					done: chunk.nextCursor === null,
				})), setError)
				.finally(() => setBusy(false));
		});
		observer.observe(marker.current);
		return () => observer.disconnect();
	}, [catalog, busy, error]);

	return (
		<Page title="Articles">
			{catalog.total !== null && <p class="muted">{catalog.total} articles in the catalog.</p>}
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
			{error && <ErrorBanner error={error} />}
			{busy && <Loading />}
			<div ref={marker} />
		</Page>
	);
}
