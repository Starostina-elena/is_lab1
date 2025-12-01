document.addEventListener('DOMContentLoaded', () => {
    const tableBody = document.querySelector('#importHistoryTable tbody');
    const msg = document.getElementById('importHistoryMessage');

    function parseDateMixed(val) {
        if (!val) return '';
        if (typeof val === 'number') {
            if (val > 1e12) {
                return new Date(val).toLocaleString();
            }
            return new Date(Math.floor(val * 1000)).toLocaleString();
        }
        try {
            const d = new Date(val);
            if (!isNaN(d.getTime())) return d.toLocaleString();
        } catch (e) {}
        return String(val);
    }

    function renderRow(op) {
        const tr = document.createElement('tr');
        const idTd = document.createElement('td'); idTd.textContent = op.id; tr.appendChild(idTd);
        const createdTd = document.createElement('td'); createdTd.textContent = parseDateMixed(op.createdAt); tr.appendChild(createdTd);
        const statusTd = document.createElement('td'); statusTd.textContent = op.status || ''; tr.appendChild(statusTd);
        const processedTd = document.createElement('td'); processedTd.textContent = (op.processedCount != null ? op.processedCount : ''); tr.appendChild(processedTd);
        return tr;
    }

    async function loadHistory() {
        msg.textContent = 'Загрузка истории...';
        tableBody.innerHTML = '';
        try {
            const resp = await fetch(CONTEXT_PATH + '/imports/history?page=0&size=1000', {cache: 'no-store'});
            if (!resp.ok) {
                msg.textContent = 'Ошибка загрузки истории: ' + resp.status;
                return;
            }
            const json = await resp.json();
            const content = json.content || json;
            if (!Array.isArray(content)) {
                msg.textContent = 'Неправильный формат ответа';
                return;
            }
            content.forEach(op => tableBody.appendChild(renderRow(op)));
            msg.textContent = '';
        } catch (e) {
            msg.textContent = 'Ошибка: ' + e.message;
        }
    }

    loadHistory();
});
