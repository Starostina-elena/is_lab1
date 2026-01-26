<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<!DOCTYPE html>
<html>
<head>
    <title>Загрузить данные</title>
    <link rel="stylesheet" href="${pageContext.request.contextPath}/css/main.css">
</head>
<body>
<header>
    <a href="${pageContext.request.contextPath}/" class="a-button">На главную</a>
    <a href="${pageContext.request.contextPath}/imports/history_view" class="a-button">История загрузок</a>
</header>
<h2>Загрузить JSON файлы для импорта</h2>
<div class="container">
    <form id="uploadForm" enctype="multipart/form-data" method="post" action="${pageContext.request.contextPath}/imports/upload">
        <label for="files">Выберите файлы:</label>
        <input type="file" id="files" name="files" multiple accept="application/json">
        <br>
        <button type="submit" class="a-button">Загрузить</button>
    </form>

    <div id="uploadResult"></div>
    <div id="uploadErrors"></div>
</div>

<script>
    const CONTEXT_PATH = '${pageContext.request.contextPath}';
</script>
<script src="${pageContext.request.contextPath}/js/upload.js"></script>
</body>
</html>
