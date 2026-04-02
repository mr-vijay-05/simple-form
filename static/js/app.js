const API_BASE_URL = '/api/students';
let currentStudentId = null, subjectIndex = 0;

document.addEventListener('DOMContentLoaded', function() {
    loadStudents();
    document.getElementById('studentForm').addEventListener('submit', function(e) {
        e.preventDefault();
        saveStudent();
    });
});

function showAlert(message, type = 'success') {
    const alertContainer = document.getElementById('alertContainer');
    const alertDiv = document.createElement('div');
    alertDiv.className = `alert alert-${type} alert-dismissible fade show`;
    alertDiv.innerHTML = `${message}<button type="button" class="btn-close" data-bs-dismiss="alert"></button>`;
    alertContainer.appendChild(alertDiv);
    setTimeout(() => alertDiv.remove(), 5000);
}

function showAddForm() {
    currentStudentId = null;
    document.getElementById('formTitle').textContent = 'Add New Student';
    document.getElementById('saveBtnText').textContent = 'Save Student';
    document.getElementById('studentForm').reset();
    resetSubjects();
    document.getElementById('studentFormSection').style.display = 'block';
    document.getElementById('studentListSection').style.display = 'none';
}

function showStudentList() {
    document.getElementById('studentFormSection').style.display = 'none';
    document.getElementById('studentListSection').style.display = 'block';
    loadStudents();
}

function cancelForm() {
    document.getElementById('studentForm').reset();
    showStudentList();
}

function resetSubjects() {
    document.getElementById('subjectsContainer').innerHTML = `
        <div class="subject-group mb-2">
            <div class="row g-2">
                <div class="col-md-5"><input type="text" class="form-control" name="subjectName" placeholder="Subject Name" required></div>
                <div class="col-md-5"><input type="number" class="form-control" name="marksObtained" placeholder="Marks" min="0" max="100" step="0.01" required></div>
                <div class="col-md-2"><button type="button" class="btn btn-danger btn-sm w-100" onclick="removeSubject(this)" style="display: none;"><i class="bi bi-trash"></i></button></div>
            </div>
        </div>`;
    subjectIndex = 0;
    updateDeleteButtons();
}

function addSubject() {
    const container = document.getElementById('subjectsContainer');
    const newDiv = document.createElement('div');
    newDiv.className = 'subject-group mb-2';
    newDiv.innerHTML = `
        <div class="row g-2">
            <div class="col-md-5"><input type="text" class="form-control" name="subjectName" placeholder="Subject Name" required></div>
            <div class="col-md-5"><input type="number" class="form-control" name="marksObtained" placeholder="Marks" min="0" max="100" step="0.01" required></div>
            <div class="col-md-2"><button type="button" class="btn btn-danger btn-sm w-100" onclick="removeSubject(this)"><i class="bi bi-trash"></i></button></div>
        </div>`;
    container.appendChild(newDiv);
    updateDeleteButtons();
}

function removeSubject(button) {
    button.closest('.subject-group').remove();
    updateDeleteButtons();
}

function updateDeleteButtons() {
    const groups = document.querySelectorAll('.subject-group');
    groups.forEach(group => {
        const btn = group.querySelector('.btn-danger');
        btn.style.display = groups.length > 1 ? 'block' : 'none';
    });
}

function collectFormData() {
    const data = {
        studentName: document.getElementById('studentName').value.trim(),
        rollNumber: document.getElementById('rollNumber').value.trim(),
        marks: []
    };
    
    document.querySelectorAll('.subject-group').forEach(group => {
        const subject = group.querySelector('input[name="subjectName"]').value.trim();
        const marks = group.querySelector('input[name="marksObtained"]').value;
        if (subject && marks) {
            data.marks.push({subjectName: subject, marksObtained: parseFloat(marks)});
        }
    });
    
    return data;
}

async function saveStudent() {
    try {
        const studentData = collectFormData();
        
        if (!studentData.studentName) {
            showAlert('Student name is required', 'danger');
            return;
        }
        if (!studentData.rollNumber) {
            showAlert('Roll number is required', 'danger');
            return;
        }
        if (studentData.marks.length === 0) {
            showAlert('At least one subject with marks is required', 'danger');
            return;
        }
        
        const url = currentStudentId ? `${API_BASE_URL}/${currentStudentId}` : API_BASE_URL;
        const method = currentStudentId ? 'PUT' : 'POST';
        
        const response = await fetch(url, {
            method: method,
            headers: {'Content-Type': 'application/json'},
            body: JSON.stringify(studentData)
        });
        
        const result = await response.json();
        
        if (response.ok) {
            showAlert(result.message, 'success');
            document.getElementById('studentForm').reset();
            showStudentList();
        } else {
            showAlert(result.error || 'Error saving student', 'danger');
        }
    } catch (error) {
        console.error('Error saving student:', error);
        showAlert('Error saving student. Please try again.', 'danger');
    }
}

async function loadStudents() {
    const tableBody = document.getElementById('studentTableBody');
    const loading = document.getElementById('loadingIndicator');
    const noData = document.getElementById('noDataMessage');
    
    loading.style.display = 'block';
    noData.style.display = 'none';
    tableBody.innerHTML = '';
    
    try {
        const response = await fetch(API_BASE_URL);
        if (!response.ok) throw new Error('Failed to load students');
        
        const students = await response.json();
        loading.style.display = 'none';
        
        if (students.length === 0) {
            noData.style.display = 'block';
            return;
        }
        
        tableBody.innerHTML = students.map(student => `
            <tr>
                <td>${student.studentId}</td>
                <td>${student.studentName}</td>
                <td>${student.rollNumber}</td>
                <td>
                    <div class="btn-group">
                        <button class="btn btn-outline-primary btn-sm" onclick="editStudent(${student.studentId})" title="Edit"><i class="bi bi-pencil"></i></button>
                        <button class="btn btn-outline-danger btn-sm" onclick="deleteStudent(${student.studentId})" title="Delete"><i class="bi bi-trash"></i></button>
                    </div>
                </td>
            </tr>`).join('');
        
    } catch (error) {
        console.error('Error loading students:', error);
        loading.style.display = 'none';
        showAlert('Error loading students. Please try again.', 'danger');
    }
}

async function editStudent(studentId) {
    try {
        const response = await fetch(`${API_BASE_URL}/${studentId}`);
        if (!response.ok) throw new Error('Failed to load student details');
        
        const student = await response.json();
        currentStudentId = studentId;
        
        document.getElementById('formTitle').textContent = 'Update Student';
        document.getElementById('saveBtnText').textContent = 'Update Student';
        document.getElementById('studentId').value = student.studentId;
        document.getElementById('studentName').value = student.studentName;
        document.getElementById('rollNumber').value = student.rollNumber;
        
        const container = document.getElementById('subjectsContainer');
        container.innerHTML = '';
        
        if (student.marks && student.marks.length > 0) {
            student.marks.forEach(mark => {
                const div = document.createElement('div');
                div.className = 'subject-group mb-2';
                div.innerHTML = `
                    <div class="row g-2">
                        <div class="col-md-5"><input type="text" class="form-control" name="subjectName" value="${mark.subjectName}" required></div>
                        <div class="col-md-5"><input type="number" class="form-control" name="marksObtained" value="${mark.marksObtained}" min="0" max="100" step="0.01" required></div>
                        <div class="col-md-2"><button type="button" class="btn btn-danger btn-sm w-100" onclick="removeSubject(this)"><i class="bi bi-trash"></i></button></div>
                    </div>`;
                container.appendChild(div);
            });
        } else {
            resetSubjects();
        }
        
        updateDeleteButtons();
        document.getElementById('studentFormSection').style.display = 'block';
        document.getElementById('studentListSection').style.display = 'none';
        
    } catch (error) {
        console.error('Error loading student for editing:', error);
        showAlert('Error loading student details. Please try again.', 'danger');
    }
}

async function deleteStudent(studentId) {
    if (!confirm('Are you sure you want to delete this student? This action cannot be undone.')) return;
    
    try {
        const response = await fetch(`${API_BASE_URL}/${studentId}`, {method: 'DELETE'});
        const result = await response.json();
        
        if (response.ok) {
            showAlert(result.message, 'success');
            loadStudents();
        } else {
            showAlert(result.error || 'Error deleting student', 'danger');
        }
    } catch (error) {
        console.error('Error deleting student:', error);
        showAlert('Error deleting student. Please try again.', 'danger');
    }
}