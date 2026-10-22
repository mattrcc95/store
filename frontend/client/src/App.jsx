import { useState } from 'preact/hooks';

import { api } from '../../shared/api.js';
import { useLoad, useLoggedIn, useRoute } from '../../shared/hooks.js';
import {
	CreateUserForm, ErrorBanner, Field, Loaded, Loading, LoginPage, NotFound, Page, ProfilePage, ResetPasswordPage,
	Shell, UserPage, UserTable,
} from '../../shared/ui.jsx';
import { EUROS, articlesPath, useChunks, useSearchTerm } from './lists.js';
import { NewSalePage, SaleJournalPage } from './sales.jsx';

export { SEARCH_DELAY_MS } from './lists.js';

// Store client: for ADMIN and REGULAR users. Everybody manages their own profile, sells (new sale), browses the
// organization's sale journal and the article catalog; an ADMIN also manages the REGULAR users of their
// organization (list, view, create, delete). The SUPER_ADMIN uses the master console.

// A password reset link (#/reset-password/<token>) opens its page whether somebody is logged in or not.
export function App() {
	const route = useRoute();
	const loggedIn = useLoggedIn();
	if (route[0] === 'reset-password' && route[1]) return <ResetPasswordPage appName="Store" token={route[1]} />;
	return loggedIn
		? <ClientApp />
		: <LoginPage appName="Store" subtitle="Log in to your organization's account."
			allowedRoles={['ADMIN', 'REGULAR']}
			wrongRoleMessage="The SUPER_ADMIN logs in to the master console, not here." />;
}

// Reset links created here point back to this app.
const OWN_ADDRESS = () => `${location.origin}${location.pathname}`;

function ClientApp() {
	const route = useRoute();
	const me = useLoad(() => api('/users/me'), []);
	if (me.error) return <main class="content"><ErrorBanner error={me.error} /></main>;
	if (!me.data) return <main class="content"><Loading /></main>;

	const isAdmin = me.data.role === 'ADMIN';
	const nav = [
		...(isAdmin ? [{ href: '#/users', label: 'Users', active: route[0] === 'users' }] : []),
		{ href: '#/sale', label: 'New sale', active: route[0] === 'sale' },
		{ href: '#/journal', label: 'Sale journal', active: route[0] === 'journal' },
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
	if (section === 'sale' && !id) return <NewSalePage me={me} />;
	if (section === 'journal' && !id) return <SaleJournalPage />;
	if (section === 'articles' && !id) return <ArticlesPage />;
	if (isAdmin && section === 'users' && !id) return <UsersPage me={me} />;
	// Whoever an ADMIN can open, they can delete (only REGULARs of their own organization are visible).
	if (isAdmin && section === 'users') {
		return <UserPage id={id} back={{ href: '#/users', label: 'Users' }} canDelete={() => true} showId={false}
			resetLinkBase={OWN_ADDRESS()} />;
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

// Infinite scroll over GET /articles (see useChunks): the whole catalog, or the matches of the search box once
// typing pauses.
function ArticlesPage() {
	const [text, setText] = useState('');
	const catalog = useChunks(useSearchTerm(text), articlesPath);
	const { key: term, total } = catalog;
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
			<div ref={catalog.marker} />
		</Page>
	);
}
