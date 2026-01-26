document.addEventListener('DOMContentLoaded', () => {
    const tableBody = document.querySelector('#importHistoryTable tbody');
    const msg = document.getElementById('importHistoryMessage');

    if (!tableBody || !msg) {
        console.warn('upload_history.js: required DOM elements not found (#importHistoryTable tbody or #importHistoryMessage) — aborting script.');
        return;
    }

    if (typeof CONTEXT_PATH === 'undefined') {
        window.CONTEXT_PATH = '';
        console.warn('upload_history.js: CONTEXT_PATH is not defined in page; using empty string as fallback.');
    }

    const PAGE_SIZE = 100;
    let currentPage = 0;
    let totalPages = null;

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
        
        const idTd = document.createElement('td'); 
        idTd.textContent = op.id; 
        tr.appendChild(idTd);
        
        const fileTd = document.createElement('td');
        if (op.fileName) {
            if (op.storageObjectName && op.status === 'SUCCESS') {
                const downloadLink = document.createElement('a');
                downloadLink.href = CONTEXT_PATH + '/api/import/' + op.id + '/download';
                downloadLink.textContent = op.fileName;
                downloadLink.style.color = '#007bff';
                downloadLink.style.textDecoration = 'underline';
                fileTd.appendChild(downloadLink);
            } else {
                fileTd.textContent = op.fileName;
            }
        } else {
            fileTd.textContent = '-';
        }
        tr.appendChild(fileTd);
        
        const createdTd = document.createElement('td'); 
        createdTd.textContent = parseDateMixed(op.createdAt); 
        tr.appendChild(createdTd);
        
        const statusTd = document.createElement('td'); 
        statusTd.textContent = op.status || ''; 
        tr.appendChild(statusTd);
        
        const processedTd = document.createElement('td'); 
        processedTd.textContent = (op.processedCount != null ? op.processedCount : '-'); 
        tr.appendChild(processedTd);
        
        return tr;
    }

    function ensurePaginationControls() {
        let pager = document.getElementById('importHistoryPager');
        if (pager) return pager;
        pager = document.createElement('div');
        pager.id = 'importHistoryPager';
        pager.style.marginTop = '8px';
        pager.style.display = 'flex';
        pager.style.alignItems = 'center';
        pager.style.gap = '8px';

        const prev = document.createElement('button'); prev.id = 'ih_prev'; prev.textContent = '<'; prev.disabled = true;
        const next = document.createElement('button'); next.id = 'ih_next'; next.textContent = '>'; next.disabled = true;
        const info = document.createElement('span'); info.id = 'ih_info'; info.textContent = '';

        const pageInput = document.createElement('input');
        pageInput.type = 'number';
        pageInput.id = 'ih_page_input';
        pageInput.min = '1';
        pageInput.style.width = '64px';
        pageInput.style.padding = '2px 4px';

        const goBtn = document.createElement('button'); goBtn.id = 'ih_go'; goBtn.textContent = 'Перейти';

        prev.addEventListener('click', () => {
            if (currentPage > 0) { currentPage--; loadHistory(); }
        });
        next.addEventListener('click', () => {
            if (totalPages == null || currentPage < totalPages - 1) { currentPage++; loadHistory(); }
        });

        function doJump() {
            const v = parseInt(pageInput.value, 10);
            if (isNaN(v)) return;
            let target = v - 1;
            if (target < 0) target = 0;
            if (totalPages != null && target > totalPages - 1) target = totalPages - 1;
            if (target === currentPage) return;
            currentPage = target;
            loadHistory();
        }

        goBtn.addEventListener('click', doJump);
        pageInput.addEventListener('keydown', (e) => { if (e.key === 'Enter') { e.preventDefault(); doJump(); } });

        pager.appendChild(prev);
        pager.appendChild(info);
        pager.appendChild(pageInput);
        pager.appendChild(goBtn);
        pager.appendChild(next);

        const table = document.getElementById('importHistoryTable');
        table.parentNode.insertBefore(pager, table.nextSibling);
        return pager;
    }

    function updatePagerFromJson(json) {
        if (json && typeof json === 'object' && json.hasOwnProperty('content')) {
            const num = (typeof json.number === 'number') ? json.number : currentPage;
            const tp = (typeof json.totalPages === 'number') ? json.totalPages : null;
            currentPage = num;
            totalPages = tp;
        }
        ensurePaginationControls();
        const prev = document.getElementById('ih_prev');
        const next = document.getElementById('ih_next');
        const info = document.getElementById('ih_info');
        const pageInput = document.getElementById('ih_page_input');
        const goBtn = document.getElementById('ih_go');

        if (totalPages != null) {
            info.textContent = `Страница ${currentPage + 1} из ${totalPages}`;
            prev.disabled = currentPage <= 0;
            next.disabled = currentPage >= totalPages - 1;
            pageInput.disabled = false;
            pageInput.max = String(totalPages);
            pageInput.value = String(currentPage + 1);
            goBtn.disabled = false;
        } else {
            info.textContent = `Страница ${currentPage + 1}`;
            prev.disabled = currentPage <= 0;
            next.disabled = false;
            pageInput.disabled = true;
            pageInput.value = String(currentPage + 1);
            goBtn.disabled = true;
        }
    }

    async function loadHistory() {
        msg.textContent = 'Загрузка истории...';
        tableBody.innerHTML = '';
        try {
            const resp = await fetch(CONTEXT_PATH + '/imports/history?page=' + encodeURIComponent(currentPage) + '&size=' + PAGE_SIZE, {cache: 'no-store'});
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
            updatePagerFromJson(json);
            msg.textContent = '';
        } catch (e) {
            msg.textContent = 'Ошибка: ' + e.message;
        }
    }

    ensurePaginationControls();
    loadHistory();
});
