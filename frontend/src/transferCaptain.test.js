import { describe, it, expect, beforeEach, afterEach, vi } from 'vitest';
import { renderRosterUI, transferCaptain, captainErrorText } from './main.js';

const LINK = { href: '/api/v1/rosters/r-101/captain', method: 'PUT' };

const draftRoster = (links) => ({
    id: 'r-101', captainId: 'p-001', mapName: 'Ascent', status: 'DRAFT',
    members: [
        { slot: 1, playerId: 'p-001', playerTag: 'ProGamer#EUW', agentKey: 'jett', roleType: 'CAPTAIN' },
        { slot: 2, playerId: 'p-002', playerTag: 'Tactician#UA', agentKey: 'omen', roleType: 'PLAYER' }
    ],
    _links: links
});

function jsonResponse(status, body) {
    return {
        ok: status >= 200 && status < 300,
        status,
        json: async () => body,
        text: async () => JSON.stringify(body)
    };
}

describe('Transfer captain (HATEOAS _links.transfer_captain)', () => {
    beforeEach(() => {
        document.body.innerHTML = `
            <div id="auth-box"></div>
            <div id="roster-header"></div>
            <div id="agents-grid"></div>
            <div id="hateoas-actions"></div>
            <div id="match-result-card"></div>
        `;
        localStorage.setItem('jwt_token', 'jwt-token-for-ProGamer#EUW');
    });

    afterEach(() => {
        vi.unstubAllGlobals();
        localStorage.clear();
    });

    it('GIVEN _links.transfer_captain THEN renders select with non-captain members and MAKE CAPTAIN button', () => {
        renderRosterUI(draftRoster({ transfer_captain: LINK }));
        const select = document.getElementById('new-captain-select');
        expect(select).not.toBeNull();
        expect([...select.options].map(o => o.value)).toEqual(['p-002']);
        expect(document.getElementById('transfer-captain-btn').textContent).toBe('MAKE CAPTAIN');
    });

    it('GIVEN no transfer_captain link THEN no transfer control is rendered', () => {
        renderRosterUI(draftRoster({ add_agent: { href: '/api/v1/rosters/r-101/agents', method: 'POST' } }));
        expect(document.getElementById('transfer-captain-btn')).toBeNull();
    });

    it('GIVEN 200 OK THEN sends PUT with newCaptainId and re-fetches the roster', async () => {
        const updated = {
            ...draftRoster({ self: { href: '/api/v1/rosters/r-101', method: 'GET' } }),
            captainId: 'p-002'
        };
        const fetchMock = vi.fn()
            .mockResolvedValueOnce(jsonResponse(200, {}))
            .mockResolvedValueOnce(jsonResponse(200, updated));
        vi.stubGlobal('fetch', fetchMock);

        const result = await transferCaptain(LINK, 'p-002');

        expect(result.ok).toBe(true);
        const [url, opts] = fetchMock.mock.calls[0];
        expect(url).toMatch(/\/api\/v1\/rosters\/r-101\/captain$/);
        expect(opts.method).toBe('PUT');
        expect(JSON.parse(opts.body)).toEqual({ newCaptainId: 'p-002' });
        expect(opts.headers.Authorization).toBe('Bearer jwt-token-for-ProGamer#EUW');

        // Re-GET: другий виклик — GET ростеру, і UI перемальовано без кнопки передачі
        expect(fetchMock).toHaveBeenCalledTimes(2);
        expect(fetchMock.mock.calls[1][0]).toMatch(/\/api\/v1\/rosters\/r-101$/);
        expect(document.getElementById('transfer-captain-btn')).toBeNull();
    });

    it.each([
        [400, 'SELF_CAPTAIN_TRANSFER', 'newCaptainId must differ from the current captain ID', 'Request rejected'],
        [403, 'FORBIDDEN_NOT_CAPTAIN', 'Only roster captain (p-001) can perform this action', 'Only the current captain'],
        [409, 'ROSTER_NOT_IN_DRAFT', 'Cannot transfer captain when roster status is LOCKED', 'locked or archived']
    ])('GIVEN %i from API THEN shows error and does not re-fetch', async (status, code, message, hint) => {
        const fetchMock = vi.fn().mockResolvedValueOnce(jsonResponse(status, { code, message }));
        vi.stubGlobal('fetch', fetchMock);

        const result = await transferCaptain(LINK, 'p-002');

        expect(result.ok).toBe(false);
        expect(result.status).toBe(status);
        expect(fetchMock).toHaveBeenCalledTimes(1);
        const card = document.getElementById('match-result-card').textContent;
        expect(card).toContain('Transfer Captain Failed');
        expect(card).toContain(hint);
        expect(card).toContain(message);
    });

    it('GIVEN network failure THEN reports error without throwing', async () => {
        vi.stubGlobal('fetch', vi.fn().mockRejectedValueOnce(new Error('Failed to fetch')));
        const result = await transferCaptain(LINK, 'p-002');
        expect(result.ok).toBe(false);
        expect(document.getElementById('match-result-card').textContent).toContain('Failed to fetch');
    });

    it('captainErrorText falls back to status code for unknown errors', () => {
        expect(captainErrorText(502, '')).toBe('Roster service returned 502');
    });
});
