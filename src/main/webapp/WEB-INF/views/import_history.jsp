<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<!DOCTYPE html>
<html>
<head>
    <title>История импортов</title>
    <link rel="stylesheet" href="${pageContext.request.contextPath}/css/main.css">
</head>
<body>
<header>
    <a href="${pageContext.request.contextPath}/" class="a-button">На главную</a>
    <a href="${pageContext.request.contextPath}/download_data" class="a-button">Загрузить данные</a>
</header>
<h2>История загрузок</h2>
<div class="container">
    <table id="importHistoryTable" class="data-table">
        <thead>
        <tr>
            <th>ID</th>
            <th>Файл</th>
            <th>Создано</th>
            <th>Статус</th>
            <th>Обработано</th>
        </tr>
        </thead>
        <tbody>
        </tbody>
    </table>
    <div id="importHistoryMessage"></div>
</div>

<script>const CONTEXT_PATH = '${pageContext.request.contextPath}';</script>
<script src="${pageContext.request.contextPath}/js/upload_history.js"></script>
</body>
</html>
