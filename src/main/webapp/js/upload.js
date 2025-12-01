document.addEventListener('DOMContentLoaded', () => {
    const form = document.getElementById('uploadForm');
    const filesInput = document.getElementById('files');
    const resultDiv = document.getElementById('uploadResult');
    const errorsDiv = document.getElementById('uploadErrors');

    if (!form) return;

    form.addEventListener('submit', async (e) => {
        e.preventDefault();
        resultDiv.innerText = '';
        errorsDiv.innerText = '';

        const files = filesInput.files;
        if (!files || files.length === 0) {
            errorsDiv.innerText = 'Выберите хотя бы один файл.';
            return;
        }

        const fd = new FormData();
        for (let i = 0; i < files.length; i++) {
            fd.append('files', files[i]);
        }

        const submitBtn = form.querySelector('button[type="submit"]');
        submitBtn.disabled = true;
        submitBtn.innerText = 'Загрузка...';

        try {
            const resp = await fetch(CONTEXT_PATH + '/imports/upload', {
                method: 'POST',
                body: fd,
            });

            if (!resp.ok) {
                const text = await resp.text();
                errorsDiv.innerText = 'Ошибка сервера: ' + resp.status + ' ' + text;
            } else {
                const json = await resp.json();
                resultDiv.innerText = 'Файлы приняты, id операций импорта: ' + JSON.stringify(json);
            }
        } catch (err) {
            errorsDiv.innerText = 'Ошибка запроса: ' + err.message;
        } finally {
            submitBtn.disabled = false;
            submitBtn.innerText = 'Загрузить';
        }
    });
});

